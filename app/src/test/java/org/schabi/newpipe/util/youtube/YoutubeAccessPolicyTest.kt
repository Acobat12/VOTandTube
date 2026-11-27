package org.schabi.newpipe.util.youtube

import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException

class YoutubeAccessPolicyTest {
    private class Store : YoutubeAccessStore {
        var selection: YoutubeAccessSelection? = null
        var writes = 0
        override fun load() = selection
        override fun save(selection: YoutubeAccessSelection) {
            this.selection = selection
            writes++
        }
        override fun clear() {
            selection = null
        }
    }
    private val store = Store()
    private var now = 1000L
    private fun policy() = YoutubeAccessPolicy(store) { now }
    private fun bot() = SignInConfirmNotBotException("LOGIN_REQUIRED: Sign in to confirm that you're not a bot")

    @Test
    fun primaryKeepsWorkingWithoutProbingOtherProfiles() {
        val policy = policy()
        val tried = mutableListOf<YoutubeAccessWay>()
        repeat(10) {
            policy.acquire {
                tried += it
                "video"
            }
        }
        assertEquals(List(10) { YoutubeAccessWay.NATIVE }, tried)
        assertNull(store.selection)
        assertEquals(0, store.writes)
    }

    @Test
    fun metadataSuccessDoesNotSaveUntilPlaybackIsConfirmed() {
        val policy = policy()
        val acquired = policy.acquire { if (it == YoutubeAccessWay.NATIVE) throw bot() else "video" }
        assertEquals(YoutubeAccessWay.WEBKIT, acquired.way)
        assertNull(store.selection)
        assertTrue(policy.confirm(acquired.way, acquired.epoch, "HTTP"))
        assertEquals(YoutubeAccessWay.WEBKIT, store.selection?.way())
        assertEquals("standard", store.selection?.deliveryPolicy)
        assertEquals("HTTP", store.selection?.lastDelivery)
    }

    @Test
    fun processRestartStartsWithSavedWorkingProfileNotInitialDefault() {
        val first = policy()
        assertTrue(first.confirm(YoutubeAccessWay.WEBKIT, first.epoch, "DASH"))
        val restarted = policy()
        val tried = mutableListOf<YoutubeAccessWay>()
        repeat(8) {
            restarted.acquire {
                tried += it
                "video"
            }
        }
        assertEquals(List(8) { YoutubeAccessWay.WEBKIT }, tried)
        assertEquals(1, store.writes)
    }

    @Test
    fun savedProfileFailureFindsAlternativeButDoesNotPersistItPrematurely() {
        val policy = policy()
        policy.confirm(YoutubeAccessWay.WEBKIT, policy.epoch, "HLS")
        val tried = mutableListOf<YoutubeAccessWay>()
        val acquired = policy.acquire {
            tried += it
            if (it == YoutubeAccessWay.WEBKIT) throw bot() else "video"
        }
        assertEquals(listOf(YoutubeAccessWay.WEBKIT, YoutubeAccessWay.NATIVE), tried)
        assertEquals(YoutubeAccessWay.WEBKIT, store.selection?.way())
        assertTrue(policy.confirm(acquired.way, acquired.epoch, "HTTP"))
        assertEquals(YoutubeAccessWay.NATIVE, store.selection?.way())
    }

    @Test
    fun allFailuresAreBoundedAndQuarantinedWithoutDestroyingLastSuccess() {
        val policy = policy()
        policy.confirm(YoutubeAccessWay.WEBKIT, policy.epoch, "HTTP")
        val error = assertThrows(YoutubeAccessUnavailableException::class.java) { policy.acquire<String> { throw bot() } }
        assertEquals(2, error.attempted)
        assertTrue(error.cause is SignInConfirmNotBotException)
        val waiting = assertThrows(YoutubeAccessUnavailableException::class.java) { policy.acquire { fail("No new network attempt during cooldown") } }
        assertEquals(0, waiting.attempted)
        assertEquals(YoutubeAccessWay.WEBKIT, store.selection?.way())
        now += YoutubeAccessPolicy.COOLDOWN_MILLIS
        assertEquals(YoutubeAccessWay.WEBKIT, policy.candidates().first())
    }

    @Test
    fun unrelatedErrorsNeverSwitchProfileOrQuarantineIt() {
        val failures = listOf(
            UnknownHostException(), SocketTimeoutException(), InterruptedIOException(), IOException("offline"),
            CancellationException(), PrivateContentException("private"), AgeRestrictedContentException("age"),
            ContentNotAvailableException("removed"), ContentNotAvailableException("LOGIN_REQUIRED: real login required"),
            ReCaptchaException("429", "https://www.youtube.com/"), IllegalStateException("Yandex OAuth HTTP 400"),
            IllegalStateException("VOT failed"), IOException("HTTP 403")
        )
        for (failure in failures) {
            val policy = policy()
            var calls = 0
            val caught = assertThrows(Exception::class.java) {
                policy.acquire<String> {
                    calls++
                    throw failure
                }
            }
            assertSame(failure, caught)
            assertEquals(1, calls)
            assertEquals(YoutubeAccessWay.NATIVE, policy.candidates().first())
            assertNull(store.selection)
        }
    }

    @Test
    fun wrappedBotVerdictIsEligibleButWrappedCancellationIsNot() {
        assertTrue(YoutubeAccessFailure.allowsFallback(IllegalStateException(bot())))
        assertFalse(YoutubeAccessFailure.allowsFallback(InterruptedIOException().apply { initCause(bot()) }))
        assertFalse(YoutubeAccessFailure.allowsFallback(CancellationException().apply { initCause(bot()) }))
    }

    @Test
    fun sabrOnlyVerdictCanTriggerOneCompatibleAlternative() {
        val tried = mutableListOf<YoutubeAccessWay>()
        val acquired = policy().acquire {
            tried += it
            if (it == YoutubeAccessWay.NATIVE) throw YoutubeSabrOnlyException() else "standard streams"
        }
        assertEquals(YoutubeAccessWay.WEBKIT, acquired.way)
        assertEquals(2, tried.size)
    }

    @Test
    fun badSchemaUnknownProfileAndUnsupportedDeliveryPolicyDoNotSelectFictionalWays() {
        for (selection in listOf(
            YoutubeAccessSelection(schema = 7, wayId = YoutubeAccessWay.WEBKIT.id),
            YoutubeAccessSelection(wayId = "ANDROID"),
            YoutubeAccessSelection(wayId = YoutubeAccessWay.WEBKIT.id, deliveryPolicy = "sabr")
        )) {
            store.selection = selection
            assertEquals(YoutubeAccessWay.NATIVE, policy().candidates().first())
        }
    }

    @Test
    fun resetClearsSelectionAndCooldownButOldInFlightProofCannotRestoreIt() {
        val policy = policy()
        val ticket = policy.acquire { "video" }
        policy.reject(ticket.way, ticket.epoch)
        policy.reset()
        assertFalse(policy.confirm(ticket.way, ticket.epoch, "HTTP"))
        policy.reject(ticket.way, ticket.epoch)
        assertEquals(YoutubeAccessWay.NATIVE, policy.candidates().first())
        assertNull(store.selection)
    }

    @Test
    fun failingProfileCannotBeReconfirmedByStaleParallelPlaybackProof() {
        val policy = policy()
        val ticket = policy.acquire { "video" }
        policy.reject(ticket.way, ticket.epoch)
        assertFalse(policy.confirm(ticket.way, ticket.epoch, "HTTP"))
        assertNull(store.selection)
    }

    @Test
    fun duplicateConfirmationDoesNotRewritePreferencesAndSabrIsNeverConfirmed() {
        val policy = policy()
        repeat(4) { assertTrue(policy.confirm(YoutubeAccessWay.NATIVE, policy.epoch, "HTTP")) }
        assertEquals(1, store.writes)
        assertFalse(policy.confirm(YoutubeAccessWay.WEBKIT, policy.epoch, "SABR"))
    }
}
