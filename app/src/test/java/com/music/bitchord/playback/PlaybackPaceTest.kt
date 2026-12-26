package com.music.bitchord.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackPaceTest {

    @Test
    fun `the planner keeps its full pace while the screen is on`() {
        assertEquals(PlaybackPace.ACTIVE_STEP_MS, PlaybackPace.plannerStep(true, true, 200_000L))
        assertEquals(PlaybackPace.ACTIVE_STEP_MS, PlaybackPace.plannerStep(true, false, null))
    }

    @Test
    fun `the planner rests with the screen off until a transition is near`() {
        assertEquals(PlaybackPace.RESTING_STEP_MS, PlaybackPace.plannerStep(false, true, 200_000L))
        assertEquals(PlaybackPace.ACTIVE_STEP_MS, PlaybackPace.plannerStep(false, true, 30_000L))
        assertEquals(PlaybackPace.ACTIVE_STEP_MS, PlaybackPace.plannerStep(false, true, -5L))
    }

    @Test
    fun `a track of unknown length is watched closely`() {
        assertEquals(PlaybackPace.ACTIVE_STEP_MS, PlaybackPace.plannerStep(false, true, null))
    }

    @Test
    fun `the planner rests while paused with the screen off`() {
        assertEquals(PlaybackPace.RESTING_STEP_MS, PlaybackPace.plannerStep(false, false, 1_000L))
    }

    @Test
    fun `the lyric line waits for the next line`() {
        val lines = listOf(0L, 4_000L, 9_000L)
        assertEquals(1_500L, PlaybackPace.nextLineIn(lines, 2_500L, 1f))
        assertEquals(750L, PlaybackPace.nextLineIn(lines, 2_500L, 2f))
    }

    @Test
    fun `the wait for a lyric line has limits`() {
        val lines = listOf(0L, 4_000L, 90_000L)
        assertEquals(2_000L, PlaybackPace.nextLineIn(lines, 5_000L, 1f))
        assertEquals(100L, PlaybackPace.nextLineIn(lines, 3_999L, 1f))
        assertEquals(2_000L, PlaybackPace.nextLineIn(lines, 95_000L, 1f))
        assertEquals(2_000L, PlaybackPace.nextLineIn(emptyList(), 0L, 1f))
    }
}
