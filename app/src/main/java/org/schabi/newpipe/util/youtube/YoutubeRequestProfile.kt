package org.schabi.newpipe.util.youtube

import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonWriter
import java.net.URI
import java.nio.charset.StandardCharsets.UTF_8
import org.schabi.newpipe.extractor.downloader.Request

object YoutubeRequestProfile {
    const val WEBKIT_USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"
    private val current = ThreadLocal<YoutubeAccessWay>()

    fun <T> scoped(way: YoutubeAccessWay, operation: () -> T): T {
        val previous = current.get()
        current.set(way)
        try {
            return operation()
        } finally {
            if (previous == null) current.remove() else current.set(previous)
        }
    }

    @JvmStatic
    fun adapt(request: Request): Request {
        if (current.get() != YoutubeAccessWay.WEBKIT || !isProfileRequest(request)) return request
        val body = JsonParser.`object`().from(String(request.dataToSend()!!, UTF_8))
        val client = body.getObject("context").getObject("client")
        if (client.getString("clientName") != "VISIONOS") return request
        client["clientVersion"] = "1.02"
        client["osVersion"] = "26.5.23O471"
        client["userAgent"] = WEBKIT_USER_AGENT
        val headers = request.headers().filterKeys { !it.equals("User-Agent", true) && !it.equals("X-YouTube-Client-Name", true) && !it.equals("X-YouTube-Client-Version", true) && !it.equals("X-Goog-Visitor-Id", true) }.toMutableMap()
        headers["User-Agent"] = listOf(WEBKIT_USER_AGENT)
        headers["X-YouTube-Client-Name"] = listOf("101")
        headers["X-YouTube-Client-Version"] = listOf("1.02")
        client.getString("visitorData")?.takeIf { it.isNotEmpty() }?.let { headers["X-Goog-Visitor-Id"] = listOf(it) }
        return Request(request.httpMethod(), request.url(), headers, JsonWriter.string(body).toByteArray(UTF_8), request.localization(), false)
    }

    private fun isProfileRequest(request: Request): Boolean {
        if (request.httpMethod() != "POST" || request.dataToSend() == null) return false
        val uri = URI(request.url())
        return uri.scheme == "https" && uri.host in setOf("www.youtube.com", "youtubei.googleapis.com") && uri.rawUserInfo == null && uri.port in setOf(-1, 443) && uri.path in setOf("/youtubei/v1/visitor_id", "/youtubei/v1/player")
    }

    @JvmStatic
    fun diagnostic(request: Request, status: Int, responseBody: String): String? {
        val way = current.get() ?: return null
        if (!isProfileRequest(request)) return null
        val client = runCatching { JsonParser.`object`().from(String(request.dataToSend()!!, UTF_8)).getObject("context").getObject("client") }.getOrNull() ?: return null
        if (client.getString("clientName") != "VISIONOS") return null
        val verdict = runCatching { JsonParser.`object`().from(responseBody).getObject("playabilityStatus").getString("status") }.getOrNull()
        val safeVerdict = verdict?.takeIf { it in setOf("OK", "LOGIN_REQUIRED", "UNPLAYABLE", "ERROR", "CONTENT_CHECK_REQUIRED") } ?: "none"
        val uri = URI(request.url())
        return "way=${way.id} endpoint=${uri.path.substringAfterLast('/')} host=${uri.host} visitor=${!client.getString("visitorData", "").isEmpty()} http=$status playability=$safeVerdict"
    }

    @JvmStatic
    fun validateResponse(request: Request, status: Int, responseBody: String) {
        if (current.get() == null || status != 200 || !isProfileRequest(request) || URI(request.url()).path != "/youtubei/v1/player") return
        val input = JsonParser.`object`().from(String(request.dataToSend()!!, UTF_8))
        if (input.getObject("context").getObject("client").getString("clientName") != "VISIONOS") return
        val json = runCatching { JsonParser.`object`().from(responseBody) }.getOrNull() ?: return
        val data = json.getObject("streamingData")
        if (json.getObject("playabilityStatus").getString("status") == "OK" && data.getArray("formats").isEmpty() && data.getArray("adaptiveFormats").isEmpty() && !data.getString("serverAbrStreamingUrl", "").isEmpty() && data.getString("hlsManifestUrl", "").isEmpty()) {
            throw YoutubeSabrOnlyException()
        }
    }

    @JvmStatic
    fun mediaUserAgent(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.rawUserInfo != null || uri.port !in setOf(-1, 443) || !(uri.host?.endsWith(".googlevideo.com") ?: false)) return null
        val query = uri.rawQuery.orEmpty().split('&').mapNotNull { item -> item.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        return if (query["c"] == "VISIONOS" && query["cver"] == "1.02" || Regex("/c/VISIONOS(?:/|$)").containsMatchIn(uri.rawPath) && Regex("/cver/1\\.02(?:/|$)").containsMatchIn(uri.rawPath)) WEBKIT_USER_AGENT else null
    }
}
