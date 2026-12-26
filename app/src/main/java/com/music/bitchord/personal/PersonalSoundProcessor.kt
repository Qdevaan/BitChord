package com.music.bitchord.personal

import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.FloatAudioProcessor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * The personal build's own stage of the sound chain: a headphone correction or
 * parametric equalizer, mono, crossfeed and reverb, in that order.
 *
 * One per player, all aimed by [target]. With nothing switched on it returns
 * before reading a sample, so an untouched stream stays bit for bit what it was.
 * Switching on or off fades over [FADE_MS] rather than cutting in.
 */
class PersonalSoundProcessor : FloatAudioProcessor {
    private var channels = 0
    private var sampleRate = 0

    /** What is running now: stays on the last thing asked for while that fades out. */
    private var running: SoundTuning = OFF
    private var level = 0f
    private var filters = emptyArray<Biquad>()
    private var filterState = FloatArray(0)
    private var preamp = 1f
    private val cross = Crossfeed()
    private var room: Reverb? = null

    /** Whether the last block came out altered, for the chain's limiter. */
    var isShaping = false
        private set

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        channels = channelCount
        cross.configure(sampleRate)
        room = null
        // A new stream starts on the setting in force, not on its way to it.
        val now = target
        level = if (now.isOff) 0f else 1f
        aim(now)
    }

    private fun aim(tuning: SoundTuning) {
        running = tuning
        val bands = tuning.curve?.bands.orEmpty()
        if (bands.size * channels * 2 != filterState.size) filterState = FloatArray(bands.size * channels * 2)
        filters = Array(bands.size) { Biquad.of(bands[it], sampleRate) }
        preamp = Math.pow(10.0, (tuning.curve?.preampDb ?: 0f) / 20.0).toFloat()
        if (tuning.reverb > 0f && channels in 1..2 && sampleRate > 0) {
            if (room == null) room = Reverb(sampleRate)
        } else {
            room = null
        }
    }

    /** How far the music is turned down at this moment for a voice over it. */
    private var ducked = 1f

    private fun duck(block: AudioBlock) {
        val goal = duck
        if (goal == 1f && ducked == 1f) return
        if (sampleRate <= 0) return
        val step = 1f / (sampleRate * DUCK_MS / 1000f)
        var at = 0
        repeat(block.frameCount) {
            ducked = if (ducked < goal) min(goal, ducked + step) else max(goal, ducked - step)
            repeat(block.channelCount) { block.samples[at++] *= ducked }
        }
    }

    override fun process(block: AudioBlock) {
        shape(block)
        duck(block)
        tap?.invoke(block)
    }

    private fun shape(block: AudioBlock) {
        val wanted = target
        if (wanted.isOff && level <= 0f) {
            isShaping = false
            return
        }
        if (sampleRate <= 0 || channels != block.channelCount || channels < 1) return
        // Being switched off, it plays out what was running until it has faded.
        if (!wanted.isOff && wanted !== running) aim(wanted)
        isShaping = true
        val step = 1f / (sampleRate * FADE_MS / 1000f)
        val samples = block.samples
        val reverb = room
        val wet = running.reverb
        var at = 0
        repeat(block.frameCount) {
            level = if (wanted.isOff) max(0f, level - step) else min(1f, level + step)
            val dryLeft = samples[at]
            val dryRight = if (channels > 1) samples[at + 1] else dryLeft
            for (channel in 0 until channels) samples[at + channel] = filtered(channel, samples[at + channel]) * preamp
            if (channels == 2) {
                var left = samples[at]
                var right = samples[at + 1]
                if (running.mono) {
                    left = (left + right) * 0.5f
                    right = left
                } else if (running.crossfeed > 0f) {
                    cross.next(left, right, running.crossfeed)
                    left = cross.left
                    right = cross.right
                }
                if (reverb != null) {
                    reverb.next(left, right, wet)
                    left = reverb.left
                    right = reverb.right
                }
                samples[at] = dryLeft + (left - dryLeft) * level
                samples[at + 1] = dryRight + (right - dryRight) * level
            } else {
                if (reverb != null) {
                    reverb.next(samples[at], samples[at], wet)
                    samples[at] = (reverb.left + reverb.right) * 0.5f
                }
                if (level < 1f && channels == 1) samples[at] = dryLeft + (samples[at] - dryLeft) * level
            }
            at += channels
        }
        settle()
        if (wanted.isOff && level <= 0f) aim(OFF)
    }

    private fun filtered(channel: Int, input: Float): Float {
        var x = input
        var state = channel * filters.size * 2
        for (filter in filters) {
            val y = filter.b0 * x + filterState[state]
            filterState[state] = filter.b1 * x - filter.a1 * y + filterState[state + 1]
            filterState[state + 1] = filter.b2 * x - filter.a2 * y
            state += 2
            x = y
        }
        return x
    }

    /** Numbers too small to hear slow some processors down; drop them. */
    private fun settle() {
        for (i in filterState.indices) if (abs(filterState[i]) < 1e-15f) filterState[i] = 0f
    }

    override fun flush() {
        filterState.fill(0f)
        cross.clear()
        room?.clear()
    }

    override fun reset() {
        flush()
        room = null
        channels = 0
        sampleRate = 0
        level = 0f
        isShaping = false
    }

    companion object {
        val OFF = SoundTuning()
        private const val FADE_MS = 40f
        private const val DUCK_MS = 350f

        /** Under 1 while something is being said over the music. */
        @Volatile
        var duck = 1f

        /** What every player's stage aims at. */
        @Volatile
        var target: SoundTuning = OFF

        /** Looks at the sound as it goes by, for the visualizer. Null while none is on screen. */
        @Volatile
        var tap: ((AudioBlock) -> Unit)? = null
    }
}

/**
 * Lets each ear hear a little of the other side, later and duller, as it would
 * from a pair of speakers. Tiring hard-panned records are what it is for.
 */
private class Crossfeed {
    private var delayLeft = FloatArray(1)
    private var delayRight = FloatArray(1)
    private var at = 0
    private var lowLeft = 0f
    private var lowRight = 0f
    private var pull = 1f
    var left = 0f
        private set
    var right = 0f
        private set

    fun configure(sampleRate: Int) {
        val length = (sampleRate * EAR_DELAY_MS / 1000f).toInt().coerceAtLeast(1)
        delayLeft = FloatArray(length)
        delayRight = FloatArray(length)
        at = 0
        lowLeft = 0f
        lowRight = 0f
        pull = if (sampleRate > 0) (1 - exp(-2 * PI * SHADOW_HZ / sampleRate)).toFloat() else 1f
    }

    fun next(inLeft: Float, inRight: Float, amount: Float) {
        lowLeft += (delayLeft[at] - lowLeft) * pull
        lowRight += (delayRight[at] - lowRight) * pull
        if (abs(lowLeft) < 1e-15f) lowLeft = 0f
        if (abs(lowRight) < 1e-15f) lowRight = 0f
        delayLeft[at] = inLeft
        delayRight[at] = inRight
        at = (at + 1) % delayLeft.size
        val share = amount * MAX_SHARE
        // Kept level for a sound in the middle, so turning it up doesn't turn the music up.
        val keep = 1f / (1f + share)
        left = (inLeft + lowRight * share) * keep
        right = (inRight + lowLeft * share) * keep
    }

    fun clear() {
        delayLeft.fill(0f)
        delayRight.fill(0f)
        lowLeft = 0f
        lowRight = 0f
    }

    private companion object {
        const val EAR_DELAY_MS = 0.3f
        const val SHADOW_HZ = 700.0
        const val MAX_SHARE = 0.6f
    }
}

/**
 * A room, after the well-known Schroeder and Moorer design: eight echoing lines
 * side by side, then four that blur them. The right side's lines are a little
 * longer than the left's, which is what makes it wide.
 */
private class Reverb(sampleRate: Int) {
    private class Comb(length: Int) {
        private val line = FloatArray(length)
        private var at = 0
        private var dull = 0f

        fun next(input: Float): Float {
            val out = line[at]
            dull = out * (1 - DAMP) + dull * DAMP
            if (abs(dull) < 1e-15f) dull = 0f
            line[at] = input + dull * FEEDBACK
            if (++at == line.size) at = 0
            return out
        }

        fun clear() {
            line.fill(0f)
            dull = 0f
        }
    }

    private class Blur(length: Int) {
        private val line = FloatArray(length)
        private var at = 0

        fun next(input: Float): Float {
            val held = line[at]
            val into = input + held * 0.5f
            line[at] = if (abs(into) < 1e-15f) 0f else into
            if (++at == line.size) at = 0
            return held - input
        }

        fun clear() = line.fill(0f)
    }

    private val scale = sampleRate / 44_100f
    private val combs = Array(2) { side -> Array(COMBS.size) { Comb(((COMBS[it] + side * SPREAD) * scale).toInt()) } }
    private val blurs = Array(2) { side -> Array(BLURS.size) { Blur(((BLURS[it] + side * SPREAD) * scale).toInt()) } }
    var left = 0f
        private set
    var right = 0f
        private set

    fun next(inLeft: Float, inRight: Float, amount: Float) {
        val input = (inLeft + inRight) * INPUT
        val dry = 1f - amount * 0.35f
        left = inLeft * dry + side(0, input) * amount
        right = inRight * dry + side(1, input) * amount
    }

    private fun side(side: Int, input: Float): Float {
        var sum = 0f
        for (comb in combs[side]) sum += comb.next(input)
        for (blur in blurs[side]) sum = blur.next(sum)
        return sum
    }

    fun clear() {
        combs.forEach { side -> side.forEach { it.clear() } }
        blurs.forEach { side -> side.forEach { it.clear() } }
    }

    private companion object {
        val COMBS = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        val BLURS = intArrayOf(556, 441, 341, 225)
        const val SPREAD = 23
        const val FEEDBACK = 0.86f
        const val DAMP = 0.25f
        const val INPUT = 0.03f
    }
}
