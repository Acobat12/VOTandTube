package org.schabi.newpipe.player.vot

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.upstream.DataSpec
import com.google.android.exoplayer2.upstream.HttpDataSource
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import org.schabi.newpipe.R
import org.schabi.newpipe.player.datasource.YoutubeHttpDataSource
import org.schabi.newpipe.vot.VotAudioSource
import org.schabi.newpipe.vot.VotDownloadedSource
import org.schabi.newpipe.vot.VotProgress
import org.schabi.newpipe.vot.VotSourceDownloader

class NewPipeVotDownloader(private val context: Context) : VotSourceDownloader {
    override suspend fun download(sources: List<VotAudioSource>, progress: (VotProgress) -> Unit): VotDownloadedSource {
        check(sources.isNotEmpty()) { context.getString(R.string.vot_no_audio_source) }
        val jobContext = currentCoroutineContext()
        val deadline = SystemClock.elapsedRealtime() + 10 * 60 * 1000
        var lastFailure = ""
        for ((index, source) in sources.withIndex()) {
            jobContext.ensureActive()
            val file = File.createTempFile("vot-source-", ".audio", context.cacheDir)
            var received = 0L
            try {
                runInterruptible(Dispatchers.IO) {
                    var expected = Uri.parse(source.url).getQueryParameter("clen")?.toLongOrNull() ?: -1
                    if (expected > MAX_SIZE) throw IOException(context.getString(R.string.vot_audio_too_large))
                    var lastUpdate = 0L
                    progress(
                        VotProgress(
                            "connecting",
                            -1,
                            0,
                            expected,
                            context.getString(R.string.vot_source_attempt, index + 1, sources.size)
                        )
                    )
                    file.outputStream().use { output ->
                        var done = false
                        while (!done && (expected < 0 || received < expected)) {
                            jobContext.ensureActive()
                            if (SystemClock.elapsedRealtime() > deadline) throw IOException("Source audio download timed out")
                            val start = received
                            val length = if (expected >= 0) minOf(RANGE_SIZE, expected - received) else RANGE_SIZE
                            val dataSource = YoutubeHttpDataSource.Factory()
                                .setRnParameterEnabled(true).setRangeParameterEnabled(false)
                                .setConnectTimeoutMs(15000).setReadTimeoutMs(20000).createDataSource()
                            try {
                                dataSource.open(
                                    DataSpec.Builder().setUri(source.url)
                                        .setPosition(start).setLength(length).build()
                                )
                                val headers = dataSource.responseHeaders
                                val range = headers.entries.firstOrNull { it.key.equals("Content-Range", true) }
                                    ?.value?.firstOrNull()
                                val total = range?.substringAfterLast('/')?.toLongOrNull()
                                if (total != null) expected = total
                                if (expected > MAX_SIZE) throw IOException(context.getString(R.string.vot_audio_too_large))
                                val type = headers.entries.firstOrNull { it.key.equals("Content-Type", true) }
                                    ?.value?.firstOrNull().orEmpty()
                                if (type.contains("text/", true) || type.contains("mpegurl", true)) {
                                    throw IOException(context.getString(R.string.vot_no_audio_source))
                                }
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    jobContext.ensureActive()
                                    if (SystemClock.elapsedRealtime() > deadline) throw IOException("Source audio download timed out")
                                    val count = dataSource.read(buffer, 0, buffer.size)
                                    if (count == C.RESULT_END_OF_INPUT) break
                                    if (count == 0) continue
                                    received += count
                                    if (received > MAX_SIZE) throw IOException(context.getString(R.string.vot_audio_too_large))
                                    output.write(buffer, 0, count)
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastUpdate >= 250) {
                                        progress(VotProgress("downloading", -1, received, expected))
                                        lastUpdate = now
                                    }
                                }
                                done = received - start < length
                            } catch (error: HttpDataSource.InvalidResponseCodeException) {
                                if (error.responseCode == 416 && expected < 0 && received > 0) {
                                    val end = error.headerFields.entries.firstOrNull { it.key.equals("Content-Range", true) }
                                        ?.value?.firstOrNull()?.substringAfterLast('/')?.toLongOrNull()
                                    if (end != received) throw error
                                    expected = end
                                    done = true
                                } else {
                                    throw error
                                }
                            } finally {
                                dataSource.close()
                            }
                        }
                    }
                    if (received == 0L || (expected >= 0 && received != expected)) {
                        throw IOException(context.getString(R.string.vot_audio_incomplete))
                    }
                    progress(VotProgress("downloading", -1, received, received))
                    Log.i("VotEngine", "Source audio downloaded: itag=${source.itag}, bytes=$received")
                }
                return VotDownloadedSource(file, source.url, source.itag)
            } catch (error: IOException) {
                file.delete()
                jobContext.ensureActive()
                val reason = if (error is HttpDataSource.InvalidResponseCodeException) {
                    "HTTP ${error.responseCode}"
                } else {
                    error.cause?.javaClass?.simpleName ?: error.javaClass.simpleName
                }
                lastFailure = context.getString(R.string.vot_download_failed_detail, source.itag, received, reason)
                Log.w("VotEngine", lastFailure)
                progress(VotProgress("connecting", -1, 0, -1, lastFailure))
            } catch (error: Exception) {
                file.delete()
                throw error
            }
        }
        throw IOException(lastFailure)
    }

    companion object {
        private const val RANGE_SIZE = 1024L * 1024
        private const val MAX_SIZE = 256L * 1024 * 1024
    }
}
