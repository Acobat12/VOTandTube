package org.schabi.newpipe.vot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VotOAuthSessionTest {
    private val redirect = "https://oauth.yandex.ru/verification_code"

    @Test
    fun browserUsesTheExistingAndroidSchemeWhileEmbeddedKeepsHttps() {
        val id = "ea157b0f1926441f98577deaffac0a35"
        val browserRedirect = VotOAuthSession.androidBrowserRedirectUri(id)
        assertEquals("yx$id:///auth/finish?platform=android", browserRedirect)
        assertEquals("https://yx$id.oauth.yandex.ru/auth/finish?platform=android", VotOAuthSession.androidRedirectUri(id))
        val session = VotOAuthSession(id, browserRedirect, state = "fake-browser-state")
        val redirectField = VotOAuthSession.form(mapOf("redirect_uri" to browserRedirect))
        assertTrue(session.authorizationUrl.contains(redirectField))
        assertTrue(session.exchangeBody("fake-code").contains(redirectField))
        assertTrue(session.authorizationUrl.contains("code_challenge_method=S256"))
        assertFalse(session.exchangeBody("fake-code").contains("client_secret"))
        assertTrue(runCatching { VotOAuthSession.androidBrowserRedirectUri("invalid-id") }.isFailure)
    }

    @Test
    fun restoredBrowserSchemeRedeemsOnlyTheOriginalSession() {
        val id = "ea157b0f1926441f98577deaffac0a35"
        val session = VotOAuthSession(id, VotOAuthSession.androidBrowserRedirectUri(id))
        val restored = VotOAuthSession(id, session.redirectUri, session.verifier, session.state)
        val callback = "${session.redirectUri}&cid=fake-id&state=${session.state}&code=fake-code"
        assertEquals("fake-code", restored.callbackCode(callback))
        assertEquals(session.exchangeBody("fake-code"), restored.exchangeBody(restored.callbackCode(callback)))
        assertFalse(restored.isCallback(callback.replace("/auth/finish", "/auth/other")))
        assertFalse(restored.isCallback(callback.replace("yx$id", "yx0000000000000000000000000000000a")))
        assertTrue(runCatching { restored.callbackCode("${session.redirectUri}&code=fake-code&state=wrong-state") }.isFailure)
    }

    @Test
    fun restoredSessionRedeemsTheOriginalCallbackWithTheOriginalVerifier() {
        val original = VotOAuthSession("existing-vot-client", redirect)
        val restored = VotOAuthSession(original.clientId, original.redirectUri, original.verifier, original.state)
        val callback = "$redirect?code=fake-test-code&state=${original.state}"
        assertEquals(original.authorizationUrl, restored.authorizationUrl)
        assertEquals("fake-test-code", restored.callbackCode(callback))
        assertEquals(original.exchangeBody("fake-test-code"), restored.exchangeBody(restored.callbackCode(callback)))
        assertFalse(restored.authorizationUrl.contains("/auth/finish"))
        assertFalse(restored.exchangeBody("fake-test-code").contains("client_secret"))
    }

    @Test
    fun sharedCallbackExtractsTheCodeWithoutClipboardOrRegistrationChanges() {
        val session = VotOAuthSession("test-client", redirect, state = "test-state")
        val url = "$redirect?code=test-code&state=test-state"
        assertEquals(url, session.sharedCallbackUrl("Yandex authorization\n$url"))
        assertEquals("test-code", session.callbackCode(session.sharedCallbackUrl(url)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun sharedCallbackRejectsAnotherLoginAttempt() {
        VotOAuthSession("test-client", redirect).sharedCallbackUrl("$redirect?code=test-code&state=wrong")
    }

    @Test(expected = IllegalArgumentException::class)
    fun sharedTextCannotSupplyABareCodeOrLookalikeDomain() {
        VotOAuthSession("test-client", redirect).sharedCallbackUrl("test-code https://oauth.yandex.ru.attacker.invalid/verification_code")
    }

    @Test(expected = IllegalArgumentException::class)
    fun ambiguousSharedCallbacksAreRejected() {
        val session = VotOAuthSession("test-client", redirect, state = "test-state")
        session.sharedCallbackUrl("$redirect?code=one&state=test-state\n$redirect?code=two&state=test-state")
    }

    @Test
    fun pkceMatchesTheRfc7636VectorAndNeverUsesAClientSecret() {
        val session = VotOAuthSession("test-client", redirect, "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk", "test-state")
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", session.challenge)
        assertTrue(session.authorizationUrl.contains("code_challenge_method=S256"))
        assertFalse(session.exchangeBody("test-code").contains("client_secret"))
        assertEquals("test-code", session.callbackCode("$redirect?state=test-state&code=test-code"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun stateMismatchIsRejected() {
        VotOAuthSession("test-client", redirect).callbackCode("$redirect?state=wrong&code=bad")
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateParametersAreRejected() {
        val session = VotOAuthSession("test-client", redirect)
        session.callbackCode("$redirect?state=${session.state}&code=first&code=second")
    }

    @Test
    fun manuallyTransferredCodeUsesTheSamePkceSession() {
        val session = VotOAuthSession("test-client", redirect, state = "test-state")
        assertEquals("1234567", session.manualCode(" 1234567 "))
        assertEquals("test-code", session.manualCode("$redirect?code=test-code&state=test-state"))
        assertTrue(session.exchangeBody("1234567").contains("code_verifier=${session.verifier}"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun manuallyTransferredUrlCannotBypassCallbackValidation() {
        VotOAuthSession("test-client", redirect).manualCode("https://attacker.invalid/?code=test-code")
    }

    @Test(expected = IllegalArgumentException::class)
    fun manuallyTransferredCallbackStillChecksState() {
        VotOAuthSession("test-client", redirect).manualCode("$redirect?state=wrong&code=test-code")
    }

    @Test
    fun loginNavigationAcceptsYandexRegionalDomains() {
        assertTrue(VotOAuthSession.isLoginUrl("https://passport.yandex.ru/auth"))
        assertTrue(VotOAuthSession.isLoginUrl("https://passport.yandex.com.tr/auth"))
        assertTrue(VotOAuthSession.isLoginUrl("https://id.yandex.kz:443/"))
        assertTrue(VotOAuthSession.isLoginUrl("https://ya.ru/"))
    }

    @Test
    fun loginNavigationRejectsUnsafeSchemesAndLookalikeDomains() {
        assertFalse(VotOAuthSession.isLoginUrl("http://passport.yandex.ru/auth"))
        assertFalse(VotOAuthSession.isLoginUrl("https://passport.yandex.ru.attacker.invalid/"))
        assertFalse(VotOAuthSession.isLoginUrl("https://not-yandex.ru/"))
        assertFalse(VotOAuthSession.isLoginUrl("https://attacker@passport.yandex.ru/"))
        assertFalse(VotOAuthSession.isLoginUrl("https://passport.yandex.ru:8443/"))
        assertFalse(VotOAuthSession.isLoginUrl("javascript:alert(1)"))
        assertFalse(VotOAuthSession.isLoginUrl("file:///etc/passwd"))
    }

    @Test
    fun redirectMatchingRejectsLookalikeHostsAndUnexpectedPorts() {
        val session = VotOAuthSession("test-client", redirect)
        assertFalse(session.isCallback("https://oauth.yandex.ru.attacker.invalid/verification_code"))
        assertFalse(session.isCallback("https://oauth.yandex.ru:8443/verification_code"))
        assertFalse(session.isCallback("https://user@oauth.yandex.ru/verification_code"))
        assertFalse(session.isCallback("http://oauth.yandex.ru/verification_code"))
    }

    @Test
    fun androidCallbackAcceptsReorderedParametersWithoutChangingPkce() {
        val id = "ea157b0f1926441f98577deaffac0a35"
        val callback = VotOAuthSession.androidRedirectUri(id)
        val session = VotOAuthSession(id, callback, state = "fake-android-state")
        val base = callback.substringBefore('?')
        assertEquals("fake-code", session.callbackCode("$base?state=fake-android-state&code=fake-code&platform=android"))
        assertEquals("fake-code", session.callbackCode("$base?platform=android&code=fake-code&state=fake-android-state"))
        assertTrue(session.authorizationUrl.contains("response_type=code"))
        assertTrue(session.authorizationUrl.contains("code_challenge_method=S256"))
        assertTrue(session.exchangeBody("fake-code").contains("client_id=$id"))
        assertTrue(session.exchangeBody("fake-code").contains("code_verifier=${session.verifier}"))
        assertFalse(session.exchangeBody("fake-code").contains("client_secret"))
    }

    @Test
    fun androidCallbackRejectsAnotherClientAndUnregisteredPaths() {
        val callback = VotOAuthSession.androidRedirectUri("ea157b0f1926441f98577deaffac0a35")
        val session = VotOAuthSession("test-client", callback)
        assertFalse(session.isCallback("https://yx0000000000000000000000000000000a.oauth.yandex.ru/auth/finish"))
        assertFalse(session.isCallback(callback.replace("/auth/finish", "/auth/finish/other")))
        assertFalse(session.isCallback(callback.replace("https://", "http://")))
        assertTrue(
            listOf("", "not-an-id", "../other", "EA157B0F1926441F98577DEAFFAC0A35").all {
                runCatching { VotOAuthSession.androidRedirectUri(it) }.isFailure
            }
        )
    }

    @Test
    fun callbackErrorsCannotReflectAnArbitraryCredentialIntoDiagnostics() {
        val session = VotOAuthSession("test-client", redirect, state = "fake-state")
        val error = runCatching { session.callbackCode("$redirect?state=fake-state&error=FAKE_PRIVATE_VALUE_123") }.exceptionOrNull()
        assertEquals("Yandex OAuth: unknown_error", error?.message)
    }
}
