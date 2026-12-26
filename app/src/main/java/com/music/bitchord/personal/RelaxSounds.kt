package com.music.bitchord.personal

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Sounds for sleep and focus, each worked out on the phone as it plays: nothing to download, and no loop to notice. */
enum class RelaxSound { RAIN, WAVES, WIND, FIRE, FAN, BROWN, PINK, WHITE }

/** Makes stereo samples of any blend of [RelaxSound]s. */
class RelaxMixer(private val sampleRate: Int, seed: Long = 1L) {
    private val random = Random(seed)

    /** How loud each is to be, 0 to 1. Followed a little at a time, so a slider makes no noise of its own. */
    private val wanted = FloatArray(RelaxSound.entries.size)
    private val level = FloatArray(RelaxSound.entries.size)
    private var master = 0f

    @Volatile
    var masterWanted = 1f

    private val sides = arrayOf(Side(), Side())
    private var time = 0L

    fun set(sound: RelaxSound, amount: Float) {
        wanted[sound.ordinal] = amount.coerceIn(0f, 1f)
    }

    val isSilent: Boolean get() = master < 0.001f

    /** Fills [out], interleaved left and right. */
    fun fill(out: FloatArray) {
        val glide = 1f / (sampleRate * 0.25f)
        for (frame in 0 until out.size / 2) {
            for (i in level.indices) level[i] += (wanted[i] - level[i]).coerceIn(-glide, glide)
            master += (masterWanted - master).coerceIn(-glide / 4, glide / 4)
            val seconds = time++ / sampleRate.toDouble()
            for (side in 0..1) {
                // Gently bent, so that everything at once is dense rather than broken.
                val sum = sides[side].next(seconds, side) * master
                out[frame * 2 + side] = sum / (1f + abs(sum))
            }
        }
    }

    private fun noise() = random.nextFloat() * 2f - 1f

    /** How far a one-pole filter moves a sample, for a corner at [hz]. */
    private fun pull(hz: Float) = (1 - exp(-2 * PI * hz / sampleRate)).toFloat()

    private inner class Side {
        private val pink = FloatArray(7)
        private var brown = 0f
        private var rainLow = 0f
        private var rainHigh = 0f
        private var drop = 0f
        private var dropPhase = 0.0
        private var dropStep = 0.0
        private var waveLow = 0f
        private var windLow = 0f
        private var windLower = 0f
        private var fireLow = 0f
        private var crackle = 0f
        private var crackleLow = 0f
        private var fanLow = 0f
        private val rainPull = pull(5200f)
        private val rainFloor = pull(500f)
        private val firePull = pull(160f)
        private val cracklePull = pull(2600f)
        private val fanPull = pull(420f)
        private val dropFade = exp(-1.0 / (sampleRate * 0.006)).toFloat()
        private val crackleFade = exp(-1.0 / (sampleRate * 0.004)).toFloat()

        fun next(seconds: Double, side: Int): Float {
            var sum = 0f
            fun on(sound: RelaxSound) = level[sound.ordinal]
            val white = noise()
            if (on(RelaxSound.WHITE) > 0f) sum += white * 0.22f * on(RelaxSound.WHITE)
            if (on(RelaxSound.PINK) > 0f) sum += pinkNoise(noise()) * 0.75f * on(RelaxSound.PINK)
            brown = (brown + noise() * 0.02f) * 0.998f
            if (on(RelaxSound.BROWN) > 0f) sum += brown * 1.25f * on(RelaxSound.BROWN)

            if (on(RelaxSound.RAIN) > 0f) {
                rainLow += (white - rainLow) * rainPull
                rainHigh += (rainLow - rainHigh) * rainFloor
                if (random.nextFloat() < 9f / sampleRate) {
                    drop = 0.12f + random.nextFloat() * 0.25f
                    dropPhase = 0.0
                    dropStep = 2 * PI * (900 + random.nextInt(2200)) / sampleRate
                }
                drop *= dropFade
                dropPhase += dropStep
                sum += ((rainLow - rainHigh) * 0.33f + drop * sin(dropPhase).toFloat()) * on(RelaxSound.RAIN)
            }
            if (on(RelaxSound.WAVES) > 0f) {
                // Two swells that never quite line up, a little later on one side.
                val swell = swell(seconds - side * 0.35, 11.0) * 0.75f + swell(seconds + 4 - side * 0.2, 17.3) * 0.5f
                waveLow += (noise() - waveLow) * pull(250f + 2600f * swell)
                sum += (waveLow * (0.05f + swell * 0.75f) + brown * 0.5f * (0.4f + swell)) * on(RelaxSound.WAVES)
            }
            if (on(RelaxSound.WIND) > 0f) {
                val gust = (0.5 + 0.28 * sin(seconds * 0.43 + side * 0.5) + 0.22 * sin(seconds * 0.171 + 1)).toFloat()
                windLow += (noise() - windLow) * pull(200f + 900f * gust)
                windLower += (windLow - windLower) * pull(110f)
                sum += (windLow - windLower) * (0.4f + 1.5f * gust) * on(RelaxSound.WIND)
            }
            if (on(RelaxSound.FIRE) > 0f) {
                fireLow += (noise() - fireLow) * firePull
                if (random.nextFloat() < 7f / sampleRate) crackle = 0.25f + random.nextFloat() * 0.7f
                crackle *= crackleFade
                crackleLow += (noise() * crackle - crackleLow) * cracklePull
                val flicker = (0.8 + 0.2 * sin(seconds * 1.9 + side)).toFloat()
                sum += (fireLow * 3.2f * flicker + crackleLow * 1.4f) * on(RelaxSound.FIRE)
            }
            if (on(RelaxSound.FAN) > 0f) {
                fanLow += (noise() - fanLow) * fanPull
                val hum = (sin(2 * PI * 97 * seconds) * 0.05 + sin(2 * PI * 194 * seconds) * 0.02).toFloat()
                sum += (fanLow * (1.4f + 0.12f * sin(2 * PI * 6.5 * seconds).toFloat()) + hum) * on(RelaxSound.FAN)
            }
            return sum
        }

        private fun swell(seconds: Double, period: Double): Float {
            val part = ((seconds % period + period) % period / period).toFloat()
            // Rises over the first third, then runs out slowly.
            val shape = if (part < 0.35f) part / 0.35f else 1f - (part - 0.35f) / 0.65f
            return shape * shape
        }

        /** Paul Kellet's filter, the usual way from white noise to pink. */
        private fun pinkNoise(white: Float): Float {
            pink[0] = 0.99886f * pink[0] + white * 0.0555179f
            pink[1] = 0.99332f * pink[1] + white * 0.0750759f
            pink[2] = 0.96900f * pink[2] + white * 0.1538520f
            pink[3] = 0.86650f * pink[3] + white * 0.3104856f
            pink[4] = 0.55000f * pink[4] + white * 0.5329522f
            pink[5] = -0.7616f * pink[5] - white * 0.0168980f
            val sum = pink.sum() + white * 0.5362f
            pink[6] = white * 0.115926f
            return sum * 0.11f
        }
    }
}
