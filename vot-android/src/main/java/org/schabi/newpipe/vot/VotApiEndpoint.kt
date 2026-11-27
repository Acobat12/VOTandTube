package org.schabi.newpipe.vot

// One immutable selection per translation, including its session, uploads and polls.
enum class VotApiEndpoint(val host: String) {
    DIRECT(VotProxyRouting.DIRECT_HOST),
    WORKER(VotProxyRouting.WORKER_HOST);

    val baseUrl: String get() = "https://$host"
    val useProxy: Boolean get() = this == WORKER
    val sessionUrl: String get() = url("/session/create")
    val translateUrl: String get() = url("/video-translation/translate")

    fun url(path: String): String {
        val url = baseUrl + path
        require(VotProxyRouting.permitsRequest(url, useProxy)) { "Unsupported VOT API path" }
        return url
    }

    fun diagnostics(): String = "[VOT][API] proxyEnabled=$useProxy baseUrl=$baseUrl sessionUrl=$sessionUrl translateUrl=$translateUrl"

    companion object {
        fun from(useProxy: Boolean): VotApiEndpoint = if (useProxy) WORKER else DIRECT
    }
}
