package org.schabi.newpipe.vot

import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class VotRequestObserverTest {
    private fun execute(url: String, events: MutableList<VotRequestEvent>, status: Int = 200, failure: Boolean = false) {
        val client = OkHttpClient.Builder()
            .addInterceptor(VotRequestObserver(events::add))
            .addInterceptor { chain ->
                if (failure) throw IOException("secret exception must not be observed")
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(status).message("test").body("".toResponseBody()).build()
            }.build()
        client.newCall(Request.Builder().url(url).header("Authorization", "OAuth fake-test-token").build()).execute().close()
    }

    @Test
    fun observesRealOkHttpCallsForBothVotRoutes() {
        listOf(VotProxyRouting.DIRECT_HOST, VotProxyRouting.WORKER_HOST).forEach { host ->
            val events = mutableListOf<VotRequestEvent>()
            execute("https://$host/video-translation/translate", events, 400)
            assertEquals(listOf(VotRequestPhase.STARTED, VotRequestPhase.RESPONSE), events.map { it.phase })
            assertTrue(events.all { it.host == host && it.endpoint == VotRequestEndpoint.TRANSLATE })
            assertEquals(400, events.last().httpStatus)
            assertFalse(events.toString().contains("fake-test-token"))
        }
    }

    @Test
    fun distinguishesSessionAndUpload() {
        val events = mutableListOf<VotRequestEvent>()
        execute("https://${VotProxyRouting.WORKER_HOST}/session/create", events)
        execute("https://${VotProxyRouting.WORKER_HOST}/video-translation/audio", events)
        assertEquals(listOf(VotRequestEndpoint.SESSION, VotRequestEndpoint.UPLOAD), events.filter { it.phase == VotRequestPhase.STARTED }.map { it.endpoint })
    }

    @Test
    fun ignoresUnrelatedTrafficAndQueryParameters() {
        listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://oauth.yandex.ru/token",
            "https://${VotProxyRouting.WORKER_HOST}/video-translation/translate?token=secret",
            "https://${VotProxyRouting.WORKER_HOST}/video-translation/audio-proxy/audio.mp3"
        ).forEach { url ->
            val events = mutableListOf<VotRequestEvent>()
            execute(url, events)
            assertTrue(events.isEmpty())
        }
    }

    @Test
    fun reportsNetworkFailureWithoutExceptionOrAccountData() {
        val events = mutableListOf<VotRequestEvent>()
        try {
            execute("https://${VotProxyRouting.WORKER_HOST}/video-translation/translate", events, failure = true)
            fail("Expected transport failure")
        } catch (_: IOException) {
            assertEquals(VotRequestPhase.FAILED, events.last().phase)
            assertNull(events.last().httpStatus)
            assertFalse(events.toString().contains("secret"))
        }
    }
}
