package org.schabi.newpipe.vot

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.define
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject

data class VotVideo(
    val videoId: String,
    val durationSeconds: Long,
    val title: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val audioSources: List<VotAudioSource>,
    val options: VotOptions = VotOptions(),
    val apiToken: String? = null,
    val service: String = "youtube",
    val pageUrl: String = "",
    val debug: Boolean = false
)

data class VotAudioSource(val url: String, val itag: Int)

data class VotProgress(
    val state: String,
    val remainingSeconds: Int,
    val completed: Long = 0,
    val total: Long = -1,
    val detail: String = "",
    val retryAfterSeconds: Int = 0
)

class VotServiceException(val errorCode: String, message: String) : IllegalStateException(message)

class VotEngine(
    private val context: Context,
    private val sourceDownloader: VotSourceDownloader,
    onRequest: (VotRequestEvent) -> Unit = {}
) {
    private val client = OkHttpClient.Builder()
        .addInterceptor(VotRequestObserver { event ->
            Log.d("VotNetwork", "${event.host} ${event.endpoint} ${event.phase} ${event.httpStatus ?: ""}")
            onRequest(event)
        })
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES)
        .followRedirects(false)
        .followSslRedirects(false)
        .cache(null)
        .build()

    suspend fun translate(video: VotVideo, onProgress: (VotProgress) -> Unit): String = withContext(Dispatchers.IO) {
        val endpoint = VotApiEndpoint.from(video.options.useProxy)
        if (video.debug) Log.d("VotNetwork", endpoint.diagnostics())
        var downloadedSource: VotDownloadedSource? = null
        var translatedResult: String? = null
        val runtime = QuickJs.create(Dispatchers.IO)
        try {
            runtime.memoryLimit = 128L * 1024 * 1024
            runtime.define("VotNative") {
                function("complete") { args -> translatedResult = args[0] as String }
                function("encodeUtf8") { args -> (args[0] as String).toByteArray(Charsets.UTF_8) }
                function("decodeUtf8") { args -> (args[0] as ByteArray).toString(Charsets.UTF_8) }
                function("decodeBase64") { args -> Base64.decode(args[0] as String, Base64.DEFAULT) }
                function("hmac") { args ->
                    val algorithm = when (args[0] as String) {
                        "SHA-256" -> "HmacSHA256"
                        "SHA-1" -> "HmacSHA1"
                        else -> throw IllegalArgumentException("Unsupported HMAC algorithm")
                    }
                    Mac.getInstance(algorithm).run {
                        init(SecretKeySpec(args[1] as ByteArray, algorithm))
                        doFinal(args[2] as ByteArray)
                    }
                }
                function("log") { args -> Log.d("VotEngine", args[0] as String) }
                function("progress") { args ->
                    onProgress(
                        VotProgress(
                            args[0] as String,
                            (args[1] as Number).toInt(),
                            (args.getOrNull(2) as? Number)?.toLong() ?: 0,
                            (args.getOrNull(3) as? Number)?.toLong() ?: -1,
                            (args.getOrNull(4) as? String).orEmpty(),
                            (args.getOrNull(5) as? Number)?.toInt() ?: 0
                        )
                    )
                }
                asyncFunction("sleep") { args -> delay((args[0] as Number).toLong()) }
                asyncFunction("request") { args ->
                    val url = args[0] as String
                    if (video.debug && VotProxyRouting.permitsRequest(url, endpoint.useProxy)) {
                        Log.d("VotNetwork", "[VOT][API] requestUrl=$url")
                    }
                    request(url, args[1] as String, args[2] as ByteArray, args[3] as String, endpoint)
                }
                asyncFunction("downloadAudio") {
                    check(video.service == "youtube") { "Native source upload is only supported for YouTube" }
                    val source = downloadedSource ?: sourceDownloader.download(video.audioSources, onProgress)
                        .also { downloadedSource = it }
                    val size = source.file.length()
                    val sourceUrl = Uri.parse(source.url)
                    val fileId = JSONObject()
                        .put("downloadType", "android_api")
                        .put("itag", source.itag.takeIf { it > 0 } ?: sourceUrl.getQueryParameter("itag")?.toIntOrNull() ?: 0)
                        .put("minChunkSize", CHUNK_SIZE)
                        .put("fileSize", size.toString())
                    JSONObject()
                        .put("chunks", (size + CHUNK_SIZE - 1) / CHUNK_SIZE)
                        .put("fileId", fileId.toString())
                        .toString()
                }
                function("readAudioChunk") { args ->
                    val source = checkNotNull(downloadedSource).file
                    val offset = (args[0] as Number).toLong() * CHUNK_SIZE
                    require(offset >= 0 && offset < source.length())
                    RandomAccessFile(source, "r").use { input ->
                        input.seek(offset)
                        ByteArray(minOf(CHUNK_SIZE.toLong(), source.length() - offset).toInt()).also {
                            input.readFully(it)
                        }
                    }
                }
            }
            val script = context.assets.open("vot/engine.js").bufferedReader().use { it.readText() }
            runtime.evaluate<Any?>(script, "vot/engine.js")
            val input = JSONObject()
                .put("videoId", video.videoId)
                .put("service", video.service)
                .put("pageUrl", video.pageUrl)
                .put("debug", video.debug)
                .put("duration", video.durationSeconds)
                .put("title", video.title)
                .put("requestLang", video.sourceLanguage)
                .put("responseLang", video.targetLanguage)
                .put("apiToken", video.apiToken ?: "")
                .put("useLivelyVoice", video.options.lively)
                .put("bypassCache", video.options.bypassCache)
                .put("apiBaseUrl", endpoint.baseUrl)
                .put("forceSourceLang", video.options.sourceLanguage != "auto")
            runtime.evaluate<Any?>(
                "VotNative.complete(await VotAndroid.translate(${JSONObject.quote(input.toString())}))",
                filename = "vot-translate.mjs",
                asModule = true
            )
            val result = JSONObject(checkNotNull(translatedResult) { "Translation result was not received" })
            if (!result.optBoolean("success")) {
                throw VotServiceException(result.optString("errorCode"), result.optString("error", "Translation failed"))
            }
            result.getString("url").also { require(Uri.parse(it).scheme == "https") }
        } finally {
            runtime.close()
            downloadedSource?.file?.delete()
        }
    }

    private suspend fun request(url: String, headersJson: String, body: ByteArray, method: String, endpoint: VotApiEndpoint): String {
        require(VotProxyRouting.permitsRequest(url, endpoint.useProxy)) { "VOT request target is not allowed for this mode" }
        val headers = JSONObject(headersJson)
        if (endpoint.useProxy) {
            return execute(client.newCall(VotWorkerTransport.request(url, headers.toString(), body, method))) { response ->
                responseJson(response)
            }
        }
        val builder = Request.Builder().url(url)
        headers.keys().forEach { key -> builder.header(key, headers.getString(key)) }
        val contentType = headers.optString("Content-Type", "application/x-protobuf").toMediaTypeOrNull()
        builder.method(method, body.toRequestBody(contentType))
        return execute(client.newCall(builder.build())) { response -> responseJson(response) }
    }

    private fun responseJson(response: Response): String {
        val bytes = response.body.bytes()
        val responseHeaders = JSONObject()
        response.headers.names().forEach { responseHeaders.put(it, response.header(it)) }
        return JSONObject()
            .put("status", response.code)
            .put("headers", responseHeaders)
            .put("body", Base64.encodeToString(bytes, Base64.NO_WRAP))
            .toString()
    }

    private suspend fun <Result> execute(call: Call, transform: (Response) -> Result): Result = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, error: IOException) {
                if (continuation.isActive) continuation.resumeWithException(error)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val result = response.use(transform)
                    if (continuation.isActive) continuation.resume(result)
                } catch (error: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
            }
        })
    }

    companion object {
        private const val CHUNK_SIZE = 5295308
    }
}
