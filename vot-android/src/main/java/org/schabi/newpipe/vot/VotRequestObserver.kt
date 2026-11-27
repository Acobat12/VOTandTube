package org.schabi.newpipe.vot

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

enum class VotRequestEndpoint { SESSION, TRANSLATE, UPLOAD }
enum class VotRequestPhase { STARTED, RESPONSE, FAILED }

// Deliberately excludes URLs, request headers/bodies, account data and exception messages.
data class VotRequestEvent(
    val host: String,
    val endpoint: VotRequestEndpoint,
    val phase: VotRequestPhase,
    val httpStatus: Int? = null
)

class VotRequestObserver(private val observe: (VotRequestEvent) -> Unit) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        val useProxy = url.host == VotProxyRouting.WORKER_HOST
        if (!VotProxyRouting.permitsRequest(url.toString(), useProxy)) return chain.proceed(request)
        val endpoint = when (url.encodedPath) {
            "/session/create" -> VotRequestEndpoint.SESSION
            "/video-translation/translate" -> VotRequestEndpoint.TRANSLATE
            else -> VotRequestEndpoint.UPLOAD
        }
        val started = VotRequestEvent(url.host, endpoint, VotRequestPhase.STARTED)
        observe(started)
        try {
            return chain.proceed(request).also {
                observe(started.copy(phase = VotRequestPhase.RESPONSE, httpStatus = it.code))
            }
        } catch (error: IOException) {
            observe(started.copy(phase = VotRequestPhase.FAILED))
            throw error
        }
    }
}
