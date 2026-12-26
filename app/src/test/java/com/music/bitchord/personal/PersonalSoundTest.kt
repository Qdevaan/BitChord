package com.music.bitchord.personal

import com.music.bitchord.playback.audio.AudioBlock
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class PersonalSoundTest {
    private val rate = 48_000

    @After
    fun off() {
        PersonalSoundProcessor.target = PersonalSoundProcessor.OFF
    }

    /** Runs [seconds] of a tone through a fresh stage, a block at a time. */
    private fun run(hz: Float, left: Float = 0.25f, right: Float = 0.25f, seconds: Float = 1f): FloatArray {
        val stage = PersonalSoundProcessor().apply { configure(rate, 2) }
        val frames = (rate * seconds).toInt()
        val out = FloatArray(frames * 2)
        val block = AudioBlock(2, 512)
        var done = 0
        while (done < frames) {
            val now = minOf(512, frames - done)
            for (f in 0 until now) {
                val s = sin(2 * PI * hz * (done + f) / rate).toFloat()
                block.samples[f * 2] = s * left
                block.samples[f * 2 + 1] = s * right
            }
            block.setFrameCount(now)
            stage.process(block)
            block.samples.copyInto(out, done * 2, 0, now * 2)
            done += now
        }
        return out
    }

    /** Loudness of a channel over the second half, against the 0.25 that went in. */
    private fun FloatArray.db(channel: Int): Float {
        var sum = 0.0
        var n = 0
        for (i in size / 4 until size / 2) {
            sum += this[i * 2 + channel].toDouble().let { it * it }
            n++
        }
        return (20 * log10(sqrt(sum / n) / (0.25 / sqrt(2.0)))).toFloat()
    }

    @Test
    fun offChangesNothing() {
        off()
        val stage = PersonalSoundProcessor().apply { configure(rate, 2) }
        val block = AudioBlock(2, 64)
        val before = FloatArray(128) { sin(it * 0.7f) }
        before.copyInto(block.samples)
        block.setFrameCount(64)
        stage.process(block)
        assertArrayEquals(before, block.samples, 0f)
        assertEquals(false, stage.isShaping)
    }

    @Test
    fun readsAutoEq() {
        val curve = SoundCurve.parse(
            "Buds",
            """
            Preamp: -6.5 dB
            Filter 1: ON LSC Fc 105 Hz Gain -2.5 dB Q 0.70
            Filter 2: ON PK Fc 2500 Hz Gain 6.0 dB Q 1.41
            Filter 3: OFF PK Fc 100 Hz Gain 3.0 dB Q 1.41
            Filter 4: ON HSC Fc 10000 Hz Gain -4,0 dB Q 0.70
            """.trimIndent(),
        )
        assertNotNull(curve)
        assertEquals(-6.5f, curve!!.preampDb, 0f)
        assertEquals(listOf(BandShape.LOW_SHELF, BandShape.BELL, BandShape.HIGH_SHELF), curve.bands.map { it.shape })
        assertEquals(-4f, curve.bands[2].gainDb, 0f)
        assertNull(SoundCurve.parse("x", "hello"))
    }

    @Test
    fun filtersDoWhatTheCurveSays() {
        val curve = SoundCurve(
            "c", -3f,
            listOf(
                SoundBand(BandShape.BELL, 1000f, 6f, 1.4f),
                SoundBand(BandShape.LOW_SHELF, 100f, -5f, 0.7f),
                SoundBand(BandShape.HIGH_SHELF, 8000f, 4f, 0.7f),
            ),
        )
        PersonalSoundProcessor.target = SoundTuning(curve)
        for (hz in listOf(40f, 100f, 500f, 1000f, 3000f, 8000f, 15_000f)) {
            assertEquals("at $hz", curve.gainAt(hz), run(hz).db(0), 0.1f)
        }
        assertEquals(3f, curve.gainAt(1000f), 0.3f)
        // Far below the shelf the whole of its cut is left.
        assertEquals(-8f, curve.gainAt(20f), 0.3f)
    }

    @Test
    fun levellingTakesTheLiftBack() {
        val curve = SoundCurve("c", 0f, listOf(SoundBand(BandShape.BELL, 1000f, 9f, 1f))).levelled()
        assertEquals(-9f, curve.preampDb, 0.1f)
        assertEquals(0f, SoundCurve("c", 0f, listOf(SoundBand(gainDb = -4f))).levelled().preampDb, 0f)
    }

    @Test
    fun monoAndCrossfeed() {
        PersonalSoundProcessor.target = SoundTuning(mono = true)
        val mono = run(440f, right = 0f)
        assertEquals(-6f, mono.db(0), 0.1f)
        assertEquals(mono.db(0), mono.db(1), 0f)

        PersonalSoundProcessor.target = SoundTuning(crossfeed = 1f)
        val low = run(100f, right = 0f)
        val high = run(8000f, right = 0f)
        // The far ear hears the bass well, and the treble hardly.
        assertTrue("low ${low.db(1)}", low.db(1) in -12f..-6f)
        assertTrue("high ${high.db(1)}", high.db(1) < -25f)
        // A sound in the middle stays as loud as it was.
        assertEquals(0f, run(100f).db(0), 0.5f)
    }

    @Test
    fun reverbRingsOnAndDiesAway() {
        PersonalSoundProcessor.target = SoundTuning(reverb = 1f)
        for (hz in listOf(60f, 220f, 1000f, 5000f)) {
            val out = run(hz)
            assertTrue("peak at $hz", out.maxOf { abs(it) } < 1f)
        }
        val stage = PersonalSoundProcessor().apply { configure(rate, 2) }
        val block = AudioBlock(2, 4800)
        fun energy(input: Float): Float {
            block.samples.fill(0f)
            block.samples[0] = input
            block.samples[1] = input
            block.setFrameCount(4800)
            stage.process(block)
            return block.samples.sumOf { abs(it).toDouble() }.toFloat()
        }
        energy(1f)
        val soon = energy(0f)
        repeat(60) { energy(0f) }
        val late = energy(0f)
        assertTrue("$soon $late", soon > 0.01f && late < soon / 100)
    }

    @Test
    fun switchingFadesInsteadOfCutting() {
        off()
        val stage = PersonalSoundProcessor().apply { configure(rate, 2) }
        val block = AudioBlock(2, 480)
        fun next(): FloatArray {
            block.samples.fill(0.5f)
            block.setFrameCount(480)
            stage.process(block)
            return block.samples.copyOf()
        }
        next()
        PersonalSoundProcessor.target = SoundTuning(SoundCurve("c", -12f, listOf(SoundBand(gainDb = 0f))))
        val on = next()
        assertTrue(on[0] > 0.49f && on.last() < on[0])
        repeat(8) { next() }
        assertEquals(0.5f * 0.2512f, next().last(), 0.001f)
        PersonalSoundProcessor.target = PersonalSoundProcessor.OFF
        val going = next()
        assertTrue(going[0] < 0.14f && going.last() > going[0])
        repeat(8) { next() }
        assertEquals(0.5f, next().last(), 0f)
        assertEquals(false, stage.isShaping)
    }
}
