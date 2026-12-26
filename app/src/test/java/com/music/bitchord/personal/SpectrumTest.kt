package com.music.bitchord.personal

import com.music.bitchord.playback.audio.AudioBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpectrumTest {
    private fun heard(hz: Float): FloatArray {
        val spectrum = Spectrum(40)
        spectrum.setRate(48_000)
        val block = AudioBlock(2, 4096)
        repeat(6) { round ->
            for (f in 0 until 4096) {
                val s = 0.5f * sin(2 * PI * hz * (round * 4096 + f) / 48_000).toFloat()
                block.samples[f * 2] = s
                block.samples[f * 2 + 1] = s
            }
            block.setFrameCount(4096)
            spectrum.write(block)
        }
        return FloatArray(40).also { spectrum.read(it, delayMs = 50) }
    }

    @Test
    fun aHigherNoteStandsFurtherRight() {
        val places = listOf(60f, 250f, 1000f, 4000f, 12_000f).map { hz ->
            val bars = heard(hz)
            val at = bars.indices.maxBy { bars[it] }
            assertTrue("at $hz ${bars[at]}", bars[at] > 0.8f)
            at
        }
        assertEquals(places.sorted(), places)
        assertEquals(5, places.toSet().size)
    }

    @Test
    fun silenceIsFlat() {
        assertEquals(0f, FloatArray(40).also { Spectrum(40).read(it, 0) }.max(), 0f)
        assertEquals(0f, heard(0f).max(), 0f)
    }
}
