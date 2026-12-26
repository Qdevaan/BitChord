package com.music.bitchord.personal

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

class RelaxSoundsTest {
    private val rate = 44_100

    private fun made(vararg sounds: RelaxSound, seconds: Int = 12): FloatArray {
        val mixer = RelaxMixer(rate)
        sounds.forEach { mixer.set(it, 1f) }
        val out = FloatArray(rate * 2 * seconds)
        mixer.fill(out)
        return out
    }

    private fun FloatArray.db() = 20 * log10(sqrt(drop(rate * 2).sumOf { it.toDouble() * it } / size))

    @Test
    fun allAreAboutAsLoudAsEachOther() {
        val loud = RelaxSound.entries.associateWith { made(it).db() }
        loud.forEach { (sound, db) -> assertTrue("$sound at $db in $loud", db in -29.0..-14.0) }
    }

    @Test
    fun nothingBreaksUpWithEverythingOn() {
        val out = made(*RelaxSound.entries.toTypedArray())
        assertTrue("peak", out.all { !it.isNaN() && abs(it) < 1f })
    }

    @Test
    fun fadesInAndOutWithoutAStep() {
        val mixer = RelaxMixer(rate)
        val quiet = FloatArray(rate * 2)
        mixer.fill(quiet)
        assertTrue("silent with nothing on", quiet.all { it == 0f })
        mixer.set(RelaxSound.BROWN, 1f)
        val out = FloatArray(rate * 2 * 3)
        mixer.fill(out)
        // Neighbours on one side stay close together all the way up.
        val step = (2 until out.size).maxOf { abs(out[it] - out[it - 2]) }
        assertTrue("step $step", step < 0.2f)
        mixer.masterWanted = 0f
        mixer.fill(FloatArray(rate * 2 * 3))
        assertTrue(mixer.isSilent)
    }
}
