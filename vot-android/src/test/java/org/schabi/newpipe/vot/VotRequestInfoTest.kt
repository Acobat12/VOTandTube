package org.schabi.newpipe.vot

import org.junit.Assert.*
import org.junit.Test

class VotRequestInfoTest {
    private val key = VotTranslationKey("dQw4w9WgXcQ", "en", "ru", false, VotApiEndpoint.DIRECT.baseUrl)

    @Test
    fun proxyChangeCannotReuseLocalAudio() {
        assertFalse(key.copy(apiBaseUrl = VotApiEndpoint.WORKER.baseUrl).canReuse(key, false))
        assertFalse(key.canReuse(key.copy(apiBaseUrl = VotApiEndpoint.WORKER.baseUrl), false))
        assertFalse(key.copy(apiBaseUrl = "https://another-worker.example").canReuse(key, false))
        assertTrue(key.canReuse(key, false))
    }

    @Test
    fun forceNewAlwaysExcludesLocalResult() {
        assertFalse(key.canReuse(key, true))
    }

    @Test
    fun languagesVoiceAndVideoRemainPartOfCacheIdentity() {
        listOf(key.copy(videoId = "jNQXAC9IVRw"), key.copy(source = "de"), key.copy(target = "en"), key.copy(lively = true)).forEach {
            assertFalse(key.canReuse(it, false))
        }
    }

    @Test
    fun chosenRouteDoesNotPretendThatARequestWasSent() {
        val info = VotRequestInfo(useProxy = true, forceNew = true)
        assertEquals(0, info.count)
        assertNull(info.lastEvent)
        assertNull(info.audioRoute)
    }

    @Test
    fun countsCallsNotBothRequestAndResponse() {
        val start = VotRequestEvent(VotProxyRouting.WORKER_HOST, VotRequestEndpoint.TRANSLATE, VotRequestPhase.STARTED)
        val response = start.copy(phase = VotRequestPhase.RESPONSE, httpStatus = 400)
        val info = VotRequestInfo(true, false).observe(start).observe(response)
        assertEquals(1, info.count)
        assertEquals(response, info.lastEvent)
        assertEquals(2, info.observe(start).observe(start.copy(phase = VotRequestPhase.FAILED)).count)
    }

    @Test
    fun audioRoutingIsIndependentOfApiProxy() {
        assertEquals(VotAudioRoute.SERVER_URL, VotRequestInfo(false, false).withAudio().audioRoute)
        assertEquals(VotAudioRoute.SERVER_URL, VotRequestInfo(true, false).withAudio().audioRoute)
    }

    @Test
    fun newEndpointNeedsANewRequestEvenWhenTheServerReturnsTheSameAudio() {
        val worker = key.copy(apiBaseUrl = VotApiEndpoint.WORKER.baseUrl)
        assertFalse(worker.canReuse(key, false))
        assertTrue(worker.canReuse(worker, false))
        assertFalse(key.canReuse(worker, false))
    }
}
