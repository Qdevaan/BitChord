package com.music.bitchord.playback

/**
 * How often playback's own checks run.
 *
 * Several loops watch the playhead for as long as the service lives: the
 * crossfade planner, the direct source window and the lyric line on the lock
 * screen. Each is cheap, but together they woke the processor several times a
 * second through hours of playback with the screen off, and while paused.
 * These rules let them rest while nothing they watch for can happen soon.
 */
internal object PlaybackPace {

    /** Whether somebody can see the phone. Kept by the playback service's screen receiver. */
    @Volatile
    var screenOn: Boolean = true

    /** The pace of a check whose answer can matter at any moment. */
    const val ACTIVE_STEP_MS = 250L

    /** The pace of one that has nothing to do yet. */
    const val RESTING_STEP_MS = 1_000L

    /** From this long before a transition on, the planner runs at its full pace. */
    const val TRANSITION_NEAR_MS = 30_000L

    /**
     * The wait until the transition planner looks again while it is idle.
     * [untilTransitionMs] is null when the track's length isn't known yet.
     */
    fun plannerStep(screenOn: Boolean, playing: Boolean, untilTransitionMs: Long?): Long = when {
        screenOn -> ACTIVE_STEP_MS
        !playing -> RESTING_STEP_MS
        untilTransitionMs == null -> ACTIVE_STEP_MS
        untilTransitionMs > TRANSITION_NEAR_MS -> RESTING_STEP_MS
        else -> ACTIVE_STEP_MS
    }

    /**
     * The wait until the lyric line has to change, from the times the lines
     * start at. Never longer than [longest], because a seek or a new speed can
     * bring the next line closer without anything telling the ticker.
     */
    fun nextLineIn(
        lineTimesMs: List<Long>,
        positionMs: Long,
        speed: Float,
        shortest: Long = 100L,
        longest: Long = 2_000L,
    ): Long {
        val next = lineTimesMs.firstOrNull { it > positionMs } ?: return longest
        val wait = (next - positionMs) / speed.coerceAtLeast(0.1f)
        return wait.toLong().coerceIn(shortest, longest)
    }
}
