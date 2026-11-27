package org.schabi.newpipe.vot

import java.net.URI

object VotProxyRouting {
    const val DIRECT_HOST = "api.browser.yandex.ru"
    const val WORKER_HOST = "vot-worker.kload.workers.dev"
    private val paths = setOf("/session/create", "/video-translation/translate", "/video-translation/audio")

    fun permitsRequest(url: String, useProxy: Boolean): Boolean = runCatching {
        val uri = URI(url)
        uri.scheme == "https" && uri.host == (if (useProxy) WORKER_HOST else DIRECT_HOST) &&
            uri.rawUserInfo == null && uri.port in setOf(-1, 443) && uri.rawFragment == null &&
            uri.rawQuery == null && uri.rawPath in paths
    }.getOrDefault(false)
}
