package org.schabi.newpipe.vot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VotProxyRoutingTest {
    @Test
    fun proxyIsOffByDefaultAndCannotChangeOtherOptions() {
        val original = VotOptions(sourceLanguage = "en", lively = true, originalPercent = 27)
        assertFalse(original.useProxy)
        assertEquals(original, original.copy(useProxy = true).copy(useProxy = false))
    }

    @Test
    fun eachModeAllowsOnlyItsOwnApiHostAndKnownPaths() {
        for (path in listOf("/session/create", "/video-translation/translate", "/video-translation/audio")) {
            assertTrue(VotProxyRouting.permitsRequest("https://${VotProxyRouting.DIRECT_HOST}$path", false))
            assertFalse(VotProxyRouting.permitsRequest("https://${VotProxyRouting.DIRECT_HOST}$path", true))
            assertTrue(VotProxyRouting.permitsRequest("https://${VotProxyRouting.WORKER_HOST}$path", true))
            assertFalse(VotProxyRouting.permitsRequest("https://${VotProxyRouting.WORKER_HOST}$path", false))
        }
    }

    @Test
    fun neverRoutesYoutubeOAuthSponsorBlockOrUnrelatedHosts() {
        for (host in listOf("www.youtube.com", "oauth.yandex.ru", "passport.yandex.ru", "sponsor.ajay.app", "example.com")) {
            assertFalse(VotProxyRouting.permitsRequest("https://$host/video-translation/translate", true))
            assertFalse(VotProxyRouting.permitsRequest("https://$host/video-translation/translate", false))
        }
    }

    @Test
    fun rejectsUntrustedSchemesPortsCredentialsQueriesAndPathVariants() {
        val base = "https://${VotProxyRouting.WORKER_HOST}"
        for (url in listOf(
            "$base/oauth/token", "$base/session/create?target=other", "$base/session/create#fragment",
            "$base/video-translation/../session/create", "$base:444/session/create",
            "https://user@${VotProxyRouting.WORKER_HOST}/session/create",
            "${base.replace("https:", "http:")}/session/create", "$base.evil.test/session/create", "not a URL"
        )) {
            assertFalse(url, VotProxyRouting.permitsRequest(url, true))
        }
    }

    @Test
    fun centralEndpointBuildsEveryApiPathWithoutChangingIt() {
        for (endpoint in VotApiEndpoint.entries) {
            assertEquals(endpoint, VotApiEndpoint.from(endpoint.useProxy))
            assertEquals(endpoint.baseUrl + "/session/create", endpoint.sessionUrl)
            assertEquals(endpoint.baseUrl + "/video-translation/translate", endpoint.translateUrl)
            assertEquals(endpoint.baseUrl + "/video-translation/audio", endpoint.url("/video-translation/audio"))
            assertTrue(endpoint.diagnostics().contains("baseUrl=${endpoint.baseUrl}"))
            assertTrue(runCatching { endpoint.url("/session/create?token=secret") }.isFailure)
            assertTrue(runCatching { endpoint.url("/video-translation/audio-proxy/file.mp3") }.isFailure)
        }
    }

    @Test
    fun activeEndpointIsASnapshotNotALivePreference() {
        var settings = VotOptions(useProxy = true)
        val activeEndpoint = VotApiEndpoint.from(settings.useProxy)
        settings = settings.copy(useProxy = false)
        assertEquals(VotApiEndpoint.WORKER, activeEndpoint)
        assertEquals(VotApiEndpoint.DIRECT, VotApiEndpoint.from(settings.useProxy))
        assertFalse(VotProxyRouting.permitsRequest(VotApiEndpoint.DIRECT.translateUrl, activeEndpoint.useProxy))
    }
}
