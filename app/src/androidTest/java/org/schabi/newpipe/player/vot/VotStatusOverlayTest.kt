package org.schabi.newpipe.player.vot

import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.schabi.newpipe.R
import org.schabi.newpipe.databinding.PlayerBinding
import org.schabi.newpipe.vot.VotStage
import org.schabi.newpipe.vot.VotUiState

@RunWith(AndroidJUnit4::class)
class VotStatusOverlayTest {
    private val context = ContextThemeWrapper(InstrumentationRegistry.getInstrumentation().targetContext, R.style.DarkTheme)

    private fun overlay(binding: PlayerBinding, settings: Runnable = Runnable {}): VotStatusOverlay = VotStatusOverlay(
        context,
        binding.votStatusPanel,
        binding.votStatusText,
        binding.votStatusProgress,
        binding.votStatusAnchor,
        binding.votStatusToggle,
        binding.votStatusAnchorProgress,
        binding.votStatusSettings,
        settings
    )

    @Test
    fun retryNoticeShowsActualDelayWhileTechnicalDetailsRemainInSettings() = runBlocking<Unit> {
        withContext(Dispatchers.Main) {
            val binding = PlayerBinding.inflate(LayoutInflater.from(context))
            val notice = overlay(binding)
            try {
                val failure = "fake transient HTTP 400"
                val state = VotUiState(VotStage.RETRYING, remainingSeconds = 700, detail = failure, retryAfterSeconds = 5)
                notice.update(state)
                assertEquals(context.getString(R.string.vot_waiting_retry_seconds, 700, 5), binding.votStatusText.text.toString())
                assertFalse(binding.votStatusText.text.contains(failure))
                assertTrue(VotStatusFormatter.describe(context, state).contains(failure))
                notice.update(VotUiState(VotStage.CHECKING))
                assertEquals(context.getString(R.string.vot_checking_translation), binding.votStatusText.text.toString())
                assertEquals(View.VISIBLE, binding.votStatusProgress.visibility)
            } finally {
                notice.close()
            }
        }
    }

    @Test
    fun readyNoticeHidesAndCornerButtonReopensItForThreeSeconds() = runBlocking<Unit> {
        val binding = withContext(Dispatchers.Main) { PlayerBinding.inflate(LayoutInflater.from(context)) }
        val notice = withContext(Dispatchers.Main) {
            overlay(binding).also {
                it.update(VotUiState(VotStage.PLAYING))
                assertEquals(View.VISIBLE, binding.votStatusPanel.visibility)
                assertEquals(View.VISIBLE, binding.votStatusAnchor.visibility)
            }
        }
        try {
            delay(3250)
            withContext(Dispatchers.Main) {
                assertEquals(View.GONE, binding.votStatusPanel.visibility)
                assertEquals(View.VISIBLE, binding.votStatusAnchor.visibility)
                binding.votStatusToggle.performClick()
                assertEquals(View.VISIBLE, binding.votStatusPanel.visibility)
            }
            delay(3250)
            withContext(Dispatchers.Main) {
                assertEquals(View.GONE, binding.votStatusPanel.visibility)
                assertEquals(View.VISIBLE, binding.votStatusAnchor.visibility)
            }
        } finally {
            withContext(Dispatchers.Main) { notice.close() }
        }
    }

    @Test
    fun pollingCannotKeepTheNoticeOpenAndSettingsIsASeparateAction() = runBlocking<Unit> {
        var settingsOpened = 0
        val binding = withContext(Dispatchers.Main) { PlayerBinding.inflate(LayoutInflater.from(context)) }
        val notice = withContext(Dispatchers.Main) {
            overlay(binding, Runnable { settingsOpened++ }).also { it.update(VotUiState(VotStage.WAITING, remainingSeconds = 700)) }
        }
        try {
            repeat(12) { index ->
                delay(300)
                withContext(Dispatchers.Main) { notice.update(VotUiState(VotStage.WAITING, remainingSeconds = 700 - index)) }
            }
            withContext(Dispatchers.Main) {
                assertEquals(View.GONE, binding.votStatusPanel.visibility)
                binding.votStatusToggle.performClick()
                binding.votStatusSettings.performClick()
                assertEquals(1, settingsOpened)
                notice.update(VotUiState(VotStage.WAITING, remainingSeconds = 460))
                assertEquals(View.GONE, binding.votStatusPanel.visibility)
                notice.update(VotUiState())
                assertEquals(View.GONE, binding.votStatusAnchor.visibility)
            }
        } finally {
            withContext(Dispatchers.Main) { notice.close() }
        }
    }
}
