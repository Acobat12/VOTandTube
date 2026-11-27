package org.schabi.newpipe.player.vot

import com.yandex.authsdk.YandexAuthException
import com.yandex.authsdk.YandexAuthResult

enum class VotYandexLoginState {
    IDLE,
    WAITING,
    SAVING,
    SIGNED_IN,
    CANCELLED,
    NETWORK_ERROR,
    SECURITY_ERROR,
    PROVIDER_ERROR,
    STORAGE_ERROR
}

object VotYandexLoginResult {
    fun consume(
        result: YandexAuthResult,
        saveToken: (String, Long) -> Unit,
        clearPending: () -> Unit
    ): VotYandexLoginState = when (result) {
        is YandexAuthResult.Success -> {
            val token = result.token
            if (token.value.isBlank() || token.value.length > 8192 || token.expiresIn <= 60) {
                VotYandexLoginState.PROVIDER_ERROR
            } else {
                try {
                    saveToken(token.value, token.expiresIn)
                    runCatching { clearPending() }
                    VotYandexLoginState.SIGNED_IN
                } catch (_: Exception) {
                    VotYandexLoginState.STORAGE_ERROR
                }
            }
        }

        is YandexAuthResult.Failure -> when {
            YandexAuthException.SECURITY_ERROR in result.exception.errors -> VotYandexLoginState.SECURITY_ERROR
            YandexAuthException.CONNECTION_ERROR in result.exception.errors -> VotYandexLoginState.NETWORK_ERROR
            else -> VotYandexLoginState.PROVIDER_ERROR
        }

        YandexAuthResult.Cancelled -> VotYandexLoginState.CANCELLED
    }
}
