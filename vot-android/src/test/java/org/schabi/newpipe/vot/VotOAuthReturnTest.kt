package org.schabi.newpipe.vot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VotOAuthReturnTest {
    private val id = "ea157b0f1926441f98577deaffac0a35"
    private val callback = VotOAuthSession.androidRedirectUri(id)

    @Test
    fun browserSchemeAcceptsPkceAndAdditionalPublicResponseFields() {
        val browserCallback = VotOAuthSession.androidBrowserRedirectUri(id)
        assertEquals(VotOAuthReturn.PKCE, VotOAuthReturn.classify("$browserCallback&state=fake-state&code=fake-code&cid=fake-id", id))
        assertEquals(VotOAuthReturn.PKCE, VotOAuthReturn.classify("$browserCallback&error=access_denied&state=fake-state", id))
    }

    @Test
    fun browserSchemeRejectsWrongClientPathAuthorityAndNonceShape() {
        val url = VotOAuthSession.androidBrowserRedirectUri(id) + "&code=fake-code&state=fake-state"
        listOf(
            url.replace(id, "0000000000000000000000000000000a"),
            url.replace("/auth/finish", "/auth/other"),
            url.replace("/auth/finish", "/auth%2Ffinish"),
            url.replace(":///", "://attacker.invalid/"),
            url.replace(":///", "://user@attacker.invalid/"),
            url + "&state=other-state"
        ).forEach { assertEquals(VotOAuthReturn.REJECTED, VotOAuthReturn.classify(it, id)) }
    }

    @Test
    fun originalNativeSdkSchemeResultStillUsesTheSdkValidator() {
        val browserCallback = VotOAuthSession.androidBrowserRedirectUri(id)
        assertEquals(VotOAuthReturn.SDK, VotOAuthReturn.classify("$browserCallback#access_token=fake-token&state=fake-state", id))
        assertEquals(VotOAuthReturn.REJECTED, VotOAuthReturn.classify("$browserCallback#code=fake-code&access_token=fake-token&state=fake-state", id))
    }

    @Test
    fun codeAndPermissionErrorUseThePkceRoute() {
        assertEquals(VotOAuthReturn.PKCE, VotOAuthReturn.classify("$callback&code=fake-code&state=fake-state", id))
        assertEquals(VotOAuthReturn.PKCE, VotOAuthReturn.classify("$callback&state=fake-state&error=access_denied", id))
    }

    @Test
    fun nativeSdkFallbackKeepsItsOwnFragmentValidator() {
        assertEquals(VotOAuthReturn.SDK, VotOAuthReturn.classify("$callback#access_token=fake-token&state=fake-state", id))
        assertEquals(VotOAuthReturn.SDK, VotOAuthReturn.classify("$callback#state=fake-state&error=access_denied", id))
    }

    @Test
    fun incorrectOriginsAndPathsAreRejected() {
        val url = "$callback&code=fake-code&state=fake-state"
        listOf(
            url.replace("https://", "http://"),
            url.replace(".oauth.yandex.ru", ".oauth.yandex.ru.attacker.invalid"),
            url.replace("/auth/finish", "/auth/other"),
            url.replace("/auth/finish", "/auth%2Ffinish"),
            url.replace(".ru/", ".ru:8443/"),
            url.replace("https://", "https://user@"),
            url.replace(id, "0000000000000000000000000000000a")
        ).forEach { assertEquals(VotOAuthReturn.REJECTED, VotOAuthReturn.classify(it, id)) }
    }

    @Test
    fun missingDuplicatedAndMixedResultsAreRejected() {
        listOf(
            callback,
            "$callback&code=fake-code",
            "$callback&code=fake-code&state=",
            "$callback&code=first&code=second&state=fake-state",
            "$callback&code=first&%63ode=second&state=fake-state",
            "$callback&code=fake-code&state=fake-state&error=access_denied",
            "$callback&code=fake-code&state=fake-state&access_token=fake-token",
            "$callback&code=fake-code&state=fake-state#access_token=fake-token&state=fake-state",
            "$callback#access_token=fake-token",
            "$callback#access_token=first&access_token=second&state=fake-state"
        ).forEach { assertEquals(VotOAuthReturn.REJECTED, VotOAuthReturn.classify(it, id)) }
    }

    @Test
    fun routingNeverBypassesSessionStateValidation() {
        val session = VotOAuthSession(id, callback, state = "expected-fake-state")
        val url = "$callback&code=fake-code&state=wrong-fake-state"
        assertEquals(VotOAuthReturn.PKCE, VotOAuthReturn.classify(url, id))
        assertTrue(runCatching { session.callbackCode(url) }.isFailure)
    }

    @Test
    fun malformedAndOversizedCallbacksAreRejected() {
        listOf("not a URI", "$callback&code=%XX&state=fake-state", "$callback&code=${"x".repeat(16384)}&state=fake-state")
            .forEach { assertEquals(VotOAuthReturn.REJECTED, VotOAuthReturn.classify(it, id)) }
        assertEquals(VotOAuthReturn.REJECTED, VotOAuthReturn.classify(callback, "not-an-id"))
    }
}
