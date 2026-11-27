package org.schabi.newpipe.player.vot

import com.yandex.authsdk.YandexAuthException
import com.yandex.authsdk.YandexAuthResult
import com.yandex.authsdk.YandexAuthToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class VotYandexLoginResultTest {
    @Test
    fun successSavesOnlyTheReturnedUserTokenAndClearsLegacyPendingState() {
        var stored: String? = null
        var expiry = 0L
        var cleared = false
        val state = VotYandexLoginResult.consume(
            YandexAuthResult.Success(YandexAuthToken("fake-user-a-token", 3600)),
            { token, lifetime ->
                stored = token
                expiry = lifetime
            },
            { cleared = true }
        )
        assertEquals(VotYandexLoginState.SIGNED_IN, state)
        assertEquals("fake-user-a-token", stored)
        assertEquals(3600L, expiry)
        assertEquals(true, cleared)
    }

    @Test
    fun cancelledLoginCannotOverwriteAnExistingAccount() {
        var stored = "fake-existing-token"
        var cleared = false
        assertEquals(
            VotYandexLoginState.CANCELLED,
            VotYandexLoginResult.consume(YandexAuthResult.Cancelled, { value, _ -> stored = value }, { cleared = true })
        )
        assertEquals("fake-existing-token", stored)
        assertFalse(cleared)
    }

    @Test
    fun failureDiagnosticsNeverIncludeTheProviderPayload() {
        val result = YandexAuthResult.Failure(YandexAuthException("fake-secret-data https://example.invalid/?code=private"))
        assertEquals(VotYandexLoginState.PROVIDER_ERROR, VotYandexLoginResult.consume(result, { _, _ -> error("must not save") }, {}))
        val network = YandexAuthResult.Failure(YandexAuthException(YandexAuthException.CONNECTION_ERROR))
        assertEquals(VotYandexLoginState.NETWORK_ERROR, VotYandexLoginResult.consume(network, { _, _ -> error("must not save") }, {}))
        val security = YandexAuthResult.Failure(YandexAuthException(YandexAuthException.SECURITY_ERROR))
        assertEquals(VotYandexLoginState.SECURITY_ERROR, VotYandexLoginResult.consume(security, { _, _ -> error("must not save") }, {}))
    }

    @Test
    fun blankOversizedAndNearlyExpiredTokensAreNotReportedAsSuccess() {
        for (token in listOf(YandexAuthToken("", 3600), YandexAuthToken("x".repeat(8193), 3600), YandexAuthToken("fake-token", 60))) {
            val state = VotYandexLoginResult.consume(YandexAuthResult.Success(token), { _, _ -> error("must not save") }, {})
            assertEquals(VotYandexLoginState.PROVIDER_ERROR, state)
        }
    }

    @Test
    fun missingSdkExpiryUsesItsSentinelAndStorageFailureCannotClaimSignIn() {
        var expiry = 0L
        val result = YandexAuthResult.Success(YandexAuthToken("fake-token", Long.MAX_VALUE))
        assertEquals(VotYandexLoginState.SIGNED_IN, VotYandexLoginResult.consume(result, { _, lifetime -> expiry = lifetime }, {}))
        assertEquals(Long.MAX_VALUE, expiry)
        assertEquals(VotYandexLoginState.STORAGE_ERROR, VotYandexLoginResult.consume(result, { _, _ -> throw IllegalStateException("test only") }, {}))
    }
}
