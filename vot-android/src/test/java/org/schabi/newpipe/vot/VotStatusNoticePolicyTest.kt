package org.schabi.newpipe.vot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VotStatusNoticePolicyTest {
    @Test
    fun stalledAudioRevealsRecoveryOnlyOnceAndHidesAfterThreeSeconds() {
        val policy = VotStatusNoticePolicy()
        policy.update(VotUiState(VotStage.PLAYING), 0)
        assertTrue(policy.update(VotUiState(VotStage.RECOVERING_AUDIO), 5000))
        assertFalse(policy.update(VotUiState(VotStage.RECOVERING_AUDIO), 8000))
        assertFalse(policy.update(VotUiState(VotStage.PLAYING), 9000))
    }

    @Test
    fun translationRefreshAndTemporaryRetriesDoNotKeepReopeningTheNotice() {
        val policy = VotStatusNoticePolicy()
        assertTrue(policy.update(VotUiState(VotStage.CHECKING), 0))
        assertTrue(policy.update(VotUiState(VotStage.RETRYING, retryAfterSeconds = 5), 2000))
        assertFalse(policy.update(VotUiState(VotStage.CHECKING), 7000))
        assertFalse(policy.update(VotUiState(VotStage.WAITING, remainingSeconds = 460), 7100))
        assertTrue(policy.update(VotUiState(VotStage.READY), 8000))
    }

    @Test
    fun progressDoesNotPostponeTheThreeSecondDeadline() {
        val policy = VotStatusNoticePolicy()
        assertTrue(policy.update(VotUiState(VotStage.DOWNLOADING, completed = 1), 100))
        assertTrue(policy.update(VotUiState(VotStage.DOWNLOADING, completed = 2000), 2900))
        assertEquals(200L, policy.remainingMillis(2900))
        assertFalse(policy.update(VotUiState(VotStage.DOWNLOADING, completed = 3000), 3100))
        assertFalse(policy.update(VotUiState(VotStage.DOWNLOADING, completed = 4000), 9000))
    }

    @Test
    fun readinessIsAnnouncedOnlyOnceAcrossPauseResumeAndBuffering() {
        val policy = VotStatusNoticePolicy()
        assertTrue(policy.update(VotUiState(VotStage.READY), 0))
        assertFalse(policy.update(VotUiState(VotStage.PLAYING), 3000))
        assertFalse(policy.update(VotUiState(VotStage.LOADING_AUDIO), 3100))
        assertFalse(policy.update(VotUiState(VotStage.PLAYING), 3200))
        assertFalse(policy.update(VotUiState(VotStage.MUTED), 3300))
        assertFalse(policy.update(VotUiState(VotStage.READY), 3400))
    }

    @Test
    fun userCanReopenTheLatestStatusForAnotherThreeSeconds() {
        val policy = VotStatusNoticePolicy()
        policy.update(VotUiState(VotStage.PLAYING), 0)
        policy.reveal(5000)
        assertEquals(3000L, policy.remainingMillis(5000))
        assertTrue(policy.update(VotUiState(VotStage.READY), 7900))
        assertFalse(policy.update(VotUiState(VotStage.PLAYING), 8000))
    }

    @Test
    fun errorsAndNewRequestsAreNotSilencedByPreviousReadiness() {
        val policy = VotStatusNoticePolicy()
        policy.update(VotUiState(VotStage.PLAYING), 0)
        assertTrue(policy.update(VotUiState(VotStage.ERROR, detail = "test error"), 4000))
        assertFalse(policy.update(VotUiState(VotStage.ERROR, detail = "updated test error"), 7000))
        assertTrue(policy.update(VotUiState(VotStage.REQUESTING), 8000))
        assertTrue(policy.update(VotUiState(VotStage.PLAYING), 12000))
        assertFalse(policy.update(VotUiState(), 12100))
        assertEquals(0L, policy.remainingMillis(12100))
    }

    @Test
    fun openingSettingsDismissesTheNoticeUntilAnotherImportantEvent() {
        val policy = VotStatusNoticePolicy()
        policy.update(VotUiState(VotStage.PLAYING), 0)
        policy.dismiss()
        assertFalse(policy.update(VotUiState(VotStage.PLAYING), 100))
        assertTrue(policy.update(VotUiState(VotStage.ERROR), 200))
    }
}
