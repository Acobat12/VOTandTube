package org.schabi.newpipe.util.youtube

import com.grack.nanojson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.localization.Localization

class YoutubeRequestProfileTest {
    private fun request(
        host: String = "youtubei.googleapis.com",
        endpoint: String = "/youtubei/v1/player",
        client: String = "VISIONOS",
        visitor: Boolean = true,
        scheme: String = "https"
    ): Request {
        val body = """{"context":{"client":{"clientName":"$client","clientVersion":"1.04","deviceMake":"Apple","deviceModel":"RealityDevice17,1","osName":"visionOS","osVersion":"26.6.0.23O770"${if (visitor) ",\"visitorData\":\"fake-visitor\"" else ""}}},"videoId":"jNQXAC9IVRw","cpn":"fake-cpn","contentCheckOk":true}"""
        return Request("POST", "$scheme://$host$endpoint?prettyPrint=false", mapOf("User-Agent" to listOf("native UA"), "Content-Type" to listOf("application/json"), "Accept-Language" to listOf("ru-RU")), body.toByteArray(), Localization("ru", "RU"), false)
    }
    private fun body(request: Request) = JsonParser.`object`().from(String(request.dataToSend()!!))

    @Test
    fun primaryAndUnscopedRequestsAreByteForByteUnchanged() {
        val original = request()
        assertSame(original, YoutubeRequestProfile.adapt(original))
        YoutubeRequestProfile.scoped(YoutubeAccessWay.NATIVE) { assertSame(original, YoutubeRequestProfile.adapt(original)) }
    }

    @Test
    fun compatibilityProfileChangesFullClientContextAndHeadersWithoutChangingIdentity() {
        val original = request()
        val adapted = YoutubeRequestProfile.scoped(YoutubeAccessWay.WEBKIT) { YoutubeRequestProfile.adapt(original) }
        val json = body(adapted)
        val client = json.getObject("context").getObject("client")
        assertEquals("VISIONOS", client.getString("clientName"))
        assertEquals("1.02", client.getString("clientVersion"))
        assertEquals("26.5.23O471", client.getString("osVersion"))
        assertEquals(YoutubeRequestProfile.WEBKIT_USER_AGENT, client.getString("userAgent"))
        assertEquals(listOf(YoutubeRequestProfile.WEBKIT_USER_AGENT), adapted.headers()["User-Agent"])
        assertEquals(listOf("101"), adapted.headers()["X-YouTube-Client-Name"])
        assertEquals(listOf("1.02"), adapted.headers()["X-YouTube-Client-Version"])
        assertEquals(listOf("fake-visitor"), adapted.headers()["X-Goog-Visitor-Id"])
        assertEquals("fake-visitor", client.getString("visitorData"))
        assertEquals("jNQXAC9IVRw", json.getString("videoId"))
        assertEquals("fake-cpn", json.getString("cpn"))
        assertEquals(original.url(), adapted.url())
        assertEquals(original.headers()["Accept-Language"], adapted.headers()["Accept-Language"])
        assertEquals("1.04", body(original).getObject("context").getObject("client").getString("clientVersion"))
    }

    @Test
    fun bootstrapAndPlayerUseConsistentProfileWithoutInventingVisitorData() {
        val bootstrap = request(host = "www.youtube.com", endpoint = "/youtubei/v1/visitor_id", visitor = false)
        val adapted = YoutubeRequestProfile.scoped(YoutubeAccessWay.WEBKIT) { YoutubeRequestProfile.adapt(bootstrap) }
        assertEquals("1.02", body(adapted).getObject("context").getObject("client").getString("clientVersion"))
        assertFalse(adapted.headers().containsKey("X-Goog-Visitor-Id"))
        assertFalse(body(adapted).getObject("context").getObject("client").has("visitorData"))
    }

    @Test
    fun unrelatedServicesMetadataAndUnsupportedHostsCannotBeRewritten() {
        val requests = listOf(
            request(host = "oauth.yandex.ru"),
            request(host = "api.browser.yandex.ru"),
            request(host = "youtubei.googleapis.com.evil.invalid"),
            request(host = "fake@www.youtube.com"),
            request(host = "www.youtube.com:444"),
            request(endpoint = "/youtubei/v1/next"),
            request(client = "WEB"),
            request(scheme = "http")
        )
        YoutubeRequestProfile.scoped(YoutubeAccessWay.WEBKIT) {
            requests.forEach { assertSame(it, YoutubeRequestProfile.adapt(it)) }
        }
    }

    @Test
    fun scopesAreNestedAndAlwaysClearedOnFailure() {
        val original = request()
        assertThrows(IllegalStateException::class.java) {
            YoutubeRequestProfile.scoped(YoutubeAccessWay.WEBKIT) {
                YoutubeRequestProfile.scoped(YoutubeAccessWay.NATIVE) { assertSame(original, YoutubeRequestProfile.adapt(original)) }
                assertNotSame(original, YoutubeRequestProfile.adapt(original))
                throw IllegalStateException("cancel")
            }
        }
        assertSame(original, YoutubeRequestProfile.adapt(original))
    }

    @Test
    fun profileNeverLeaksToAnotherThread() {
        val original = request()
        var other: Request? = null
        YoutubeRequestProfile.scoped(YoutubeAccessWay.WEBKIT) {
            val thread = Thread { other = YoutubeRequestProfile.adapt(original) }
            thread.start()
            thread.join()
            assertSame(original, other)
        }
    }

    @Test
    fun mediaHeadersFollowTheUrlsOwnProfileNotTheCurrentGlobalPreference() {
        val userAgent = YoutubeRequestProfile.WEBKIT_USER_AGENT
        assertEquals(userAgent, YoutubeRequestProfile.mediaUserAgent("https://r1.googlevideo.com/videoplayback?c=VISIONOS&cver=1.02&sig=fake"))
        assertEquals(userAgent, YoutubeRequestProfile.mediaUserAgent("https://manifest.googlevideo.com/api/manifest/hls_playlist/c/VISIONOS/cver/1.02/id/fake"))
        assertNull(YoutubeRequestProfile.mediaUserAgent("https://r1.googlevideo.com/videoplayback?c=VISIONOS&cver=1.04"))
        assertNull(YoutubeRequestProfile.mediaUserAgent("https://r1.googlevideo.com/videoplayback?c=WEB&cver=1.02"))
        assertNull(YoutubeRequestProfile.mediaUserAgent("https://evil.invalid/videoplayback?c=VISIONOS&cver=1.02"))
        assertNull(YoutubeRequestProfile.mediaUserAgent("https://fake@r1.googlevideo.com/videoplayback?c=VISIONOS&cver=1.02"))
    }

    @Test
    fun sabrOnlyIsAnExplicitUnsupportedDeliveryNotAFabricatedPlayableStream() {
        val request = request()
        val sabr = """{"playabilityStatus":{"status":"OK"},"streamingData":{"serverAbrStreamingUrl":"https://example.invalid/private"}}"""
        YoutubeRequestProfile.scoped(YoutubeAccessWay.NATIVE) {
            assertThrows(YoutubeSabrOnlyException::class.java) { YoutubeRequestProfile.validateResponse(request, 200, sabr) }
            YoutubeRequestProfile.validateResponse(request, 403, sabr)
            YoutubeRequestProfile.validateResponse(request, 200, sabr.replace("\"status\":\"OK\"", "\"status\":\"LOGIN_REQUIRED\""))
            YoutubeRequestProfile.validateResponse(request, 200, sabr.replace("\"serverAbrStreamingUrl\"", "\"hlsManifestUrl\""))
        }
    }

    @Test
    fun diagnosticContainsNoVisitorValueCookiesTokensOrSignedUrls() {
        val request = request()
        val response = """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"https://private.invalid/?token=fake-token"},"visitorData":"private-response"}"""
        val trace = YoutubeRequestProfile.scoped(YoutubeAccessWay.WEBKIT) { YoutubeRequestProfile.diagnostic(request, 200, response) }!!
        assertTrue(trace.contains("http=200 playability=LOGIN_REQUIRED"))
        assertTrue(trace.contains("visitor=true"))
        listOf("fake-visitor", "private-response", "fake-token", "private.invalid", "jNQXAC9IVRw").forEach { assertFalse(trace.contains(it)) }
    }
}
