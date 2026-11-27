package org.schabi.newpipe.player.vot

import android.content.Context
import java.util.Locale
import org.schabi.newpipe.R
import org.schabi.newpipe.vot.VotStage
import org.schabi.newpipe.vot.VotUiState

object VotStatusFormatter {
    @JvmStatic
    fun label(state: VotUiState): Int = when (state.stage) {
        VotStage.IDLE -> R.string.vot_translate
        VotStage.REQUESTING -> R.string.vot_button_preparing
        VotStage.CONNECTING, VotStage.DOWNLOADING, VotStage.UPLOADING -> R.string.vot_button_loading
        VotStage.WAITING, VotStage.RETRYING, VotStage.CHECKING -> R.string.vot_button_waiting
        VotStage.LOADING_AUDIO, VotStage.STARTING -> R.string.vot_button_starting
        VotStage.RECOVERING_AUDIO -> R.string.vot_button_recovering
        VotStage.AVAILABLE, VotStage.READY -> R.string.vot_button_ready
        VotStage.PLAYING -> R.string.vot_button_playing
        VotStage.MUTED -> R.string.vot_button_muted
        VotStage.ENDED -> R.string.vot_button_ended
        VotStage.ERROR -> R.string.vot_button_error
    }

    @JvmStatic
    fun describeNotice(context: Context, state: VotUiState): String = describe(context, if (state.stage == VotStage.RETRYING) state.copy(detail = "") else state)

    @JvmStatic
    fun describe(context: Context, state: VotUiState): String {
        val description = when (state.stage) {
            VotStage.IDLE -> context.getString(R.string.vot_settings_hint)

            VotStage.REQUESTING -> context.getString(R.string.vot_requesting)

            VotStage.CONNECTING -> context.getString(R.string.vot_connecting)

            VotStage.DOWNLOADING -> if (state.total > 0) {
                context.getString(R.string.vot_download_bytes, mib(state.completed), mib(state.total))
            } else {
                context.getString(R.string.vot_download_bytes_unknown, mib(state.completed))
            }

            VotStage.UPLOADING -> context.getString(R.string.vot_upload_chunks, state.completed, state.total)

            VotStage.CHECKING -> if (state.remainingSeconds > 0) {
                context.getString(R.string.vot_checking_translation_seconds, state.remainingSeconds)
            } else {
                context.getString(R.string.vot_checking_translation)
            }

            VotStage.WAITING -> if (state.remainingSeconds > 0) {
                context.getString(R.string.vot_waiting_seconds, state.remainingSeconds)
            } else {
                context.getString(R.string.vot_waiting)
            }

            VotStage.LOADING_AUDIO -> context.getString(R.string.vot_loading_translation)

            VotStage.RECOVERING_AUDIO -> context.getString(R.string.vot_recovering_audio)

            VotStage.RETRYING -> if (state.remainingSeconds > 0) {
                context.getString(R.string.vot_waiting_retry_seconds, state.remainingSeconds, state.retryAfterSeconds.takeIf { it > 0 } ?: 30)
            } else {
                context.getString(R.string.vot_waiting_retry, state.retryAfterSeconds.takeIf { it > 0 } ?: 30)
            }

            VotStage.AVAILABLE -> context.getString(R.string.vot_available)

            VotStage.READY -> context.getString(R.string.vot_ready_paused)

            VotStage.STARTING -> context.getString(R.string.vot_starting)

            VotStage.PLAYING -> context.getString(R.string.vot_playing)

            VotStage.MUTED -> context.getString(R.string.vot_muted)

            VotStage.ENDED -> context.getString(R.string.vot_ended)

            VotStage.ERROR -> context.getString(R.string.vot_error, state.detail)
        }
        val pair = if (state.sourceLanguage.isNotEmpty() && state.targetLanguage.isNotEmpty()) {
            "${state.sourceLanguage.uppercase(Locale.ROOT)} > ${state.targetLanguage.uppercase(Locale.ROOT)} / " +
                context.getString(if (state.lively) R.string.vot_voice_lively else R.string.vot_voice_standard)
        } else {
            ""
        }
        val detail = if (state.detail.isNotEmpty() && state.stage != VotStage.ERROR) "\n${state.detail}" else ""
        return listOf(pair, description + detail).filter { it.isNotEmpty() }.joinToString("\n")
    }

    private fun mib(bytes: Long): String = String.format(Locale.getDefault(), "%.1f", bytes / (1024.0 * 1024.0))
}
