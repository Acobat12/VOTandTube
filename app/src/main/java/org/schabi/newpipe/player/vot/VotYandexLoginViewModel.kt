package org.schabi.newpipe.player.vot

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yandex.authsdk.YandexAuthResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.vot.VotAccountStore

class VotYandexLoginViewModel(application: Application) : AndroidViewModel(application) {
    private val account = VotAccountStore(application)
    private val mutableState = MutableStateFlow(VotYandexLoginState.IDLE)
    val state = mutableState.asStateFlow()

    fun restorePending(waiting: Boolean) {
        if (waiting && state.value == VotYandexLoginState.IDLE) mutableState.value = VotYandexLoginState.WAITING
    }

    fun begin(): Boolean {
        if (state.value in setOf(VotYandexLoginState.WAITING, VotYandexLoginState.SAVING, VotYandexLoginState.SIGNED_IN)) return false
        mutableState.value = VotYandexLoginState.WAITING
        account.clearPendingSession()
        return true
    }

    fun launchFailed() {
        mutableState.value = VotYandexLoginState.PROVIDER_ERROR
    }

    fun receive(result: YandexAuthResult) {
        if (state.value == VotYandexLoginState.SAVING || state.value == VotYandexLoginState.SIGNED_IN) return
        mutableState.value = VotYandexLoginState.SAVING
        // The ViewModel owns saving so rotating the screen cannot drop a received token.
        viewModelScope.launch {
            mutableState.value = withContext(Dispatchers.IO) {
                VotYandexLoginResult.consume(result, account::save, account::clearPendingSession)
            }
        }
    }
}
