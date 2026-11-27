package org.schabi.newpipe.vot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VotUiStateTest {
    @Test
    fun readyAudioIsNotReportedAsPlayingBeforeItActuallyStarts() {
        assertEquals(VotStage.LOADING_AUDIO, VotUiState.playbackStage(true, false, true, false, false))
        assertEquals(VotStage.STARTING, VotUiState.playbackStage(false, false, true, false, false))
        assertEquals(VotStage.PLAYING, VotUiState.playbackStage(false, false, true, true, false))
    }

    @Test
    fun pauseMuteAndEndHaveDistinctStates() {
        assertEquals(VotStage.READY, VotUiState.playbackStage(false, false, false, false, false))
        assertEquals(VotStage.MUTED, VotUiState.playbackStage(false, false, true, true, true))
        assertEquals(VotStage.ENDED, VotUiState.playbackStage(false, true, true, false, false))
    }

    @Test
    fun availableTranslationIsNeitherBusyNorEnabled() {
        assertFalse(VotUiState(VotStage.AVAILABLE).active)
        assertFalse(VotUiState(VotStage.AVAILABLE).busy)
        assertTrue(VotUiState(VotStage.CONNECTING).busy)
        assertTrue(VotUiState(VotStage.RETRYING).busy)
        assertTrue(VotUiState(VotStage.RETRYING).active)
        assertTrue(VotUiState(VotStage.RECOVERING_AUDIO).busy)
        assertTrue(VotUiState(VotStage.RECOVERING_AUDIO).active)
        assertFalse(VotUiState(VotStage.ERROR).active)
    }
}
