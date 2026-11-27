package org.schabi.newpipe.player.vot

import android.content.Context
import com.google.android.exoplayer2.extractor.DefaultExtractorsFactory
import com.google.android.exoplayer2.extractor.mp3.Mp3Extractor
import com.google.android.exoplayer2.source.DefaultMediaSourceFactory
import com.google.android.exoplayer2.upstream.DataSource
import com.google.android.exoplayer2.upstream.DataSpec
import com.google.android.exoplayer2.upstream.DefaultDataSource
import com.google.android.exoplayer2.upstream.TransferListener
import java.util.concurrent.atomic.AtomicLong

/** A VBR MP3 byte estimate is not an accurate speech timestamp. Index only VOT audio. */
object VotAudioMediaSource {
    fun factory(context: Context, bytes: AtomicLong): DefaultMediaSourceFactory {
        val data = DefaultDataSource.Factory(context).setTransferListener(object : TransferListener {
            override fun onTransferInitializing(source: DataSource, spec: DataSpec, isNetwork: Boolean) = Unit
            override fun onTransferStart(source: DataSource, spec: DataSpec, isNetwork: Boolean) = Unit
            override fun onTransferEnd(source: DataSource, spec: DataSpec, isNetwork: Boolean) = Unit
            override fun onBytesTransferred(source: DataSource, spec: DataSpec, isNetwork: Boolean, count: Int) {
                bytes.addAndGet(count.toLong())
            }
        })
        val extractors = DefaultExtractorsFactory().setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)
        return DefaultMediaSourceFactory(data, extractors)
    }
}
