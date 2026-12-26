package com.music.bitchord.personal

import com.music.bitchord.playback.audio.AudioBlock
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The last second of sound, kept while a visualizer is on screen, and what is
 * in it by pitch. Written on the audio thread, read by the page.
 */
class Spectrum(private val bars: Int) {
    private val ring = FloatArray(RING)

    @Volatile
    private var written = 0L

    @Volatile
    private var rate = 48_000

    private val re = FloatArray(SIZE)
    private val im = FloatArray(SIZE)
    private val window = FloatArray(SIZE) { 0.5f - 0.5f * cos(2 * PI * it / (SIZE - 1)).toFloat() }

    fun setRate(sampleRate: Int) {
        if (sampleRate > 0) rate = sampleRate
    }

    fun write(block: AudioBlock) {
        val channels = block.channelCount
        var at = written
        for (frame in 0 until block.frameCount) {
            var sum = 0f
            for (channel in 0 until channels) sum += block.samples[frame * channels + channel]
            ring[(at++ and MASK).toInt()] = sum / channels
        }
        written = at
    }

    /**
     * Fills [into] with 0 to 1 a bar, low notes first, for the sound of
     * [delayMs] ago: what is processed now is heard a little later.
     */
    fun read(into: FloatArray, delayMs: Int) {
        val from = written - SIZE - rate.toLong() * delayMs / 1000
        if (from < 0 || from < written - RING) {
            into.fill(0f)
            return
        }
        for (i in 0 until SIZE) {
            re[i] = ring[((from + i) and MASK).toInt()] * window[i]
            im[i] = 0f
        }
        transform(re, im)
        val top = minOf(HIGHEST_HZ, rate * 0.45f)
        for (bar in 0 until bars) {
            val lowBin = binOf(LOWEST_HZ * (top / LOWEST_HZ).pow(bar / bars.toFloat()))
            val highBin = maxOf(lowBin + 1, binOf(LOWEST_HZ * (top / LOWEST_HZ).pow((bar + 1) / bars.toFloat())))
            var peak = 0f
            for (bin in lowBin until minOf(highBin, SIZE / 2)) {
                val size = sqrt(re[bin] * re[bin] + im[bin] * im[bin]) * 4f / SIZE
                if (size > peak) peak = size
            }
            // Music gets quieter by about 3 dB an octave; evened out so the top is not always still.
            val tilt = 3f * ln((bar + 0.5f) / bars * ln(top / LOWEST_HZ) + 1f)
            val db = 20f * log10(peak.coerceAtLeast(1e-6f)) + tilt
            into[bar] = ((db + RANGE_DB) / RANGE_DB).coerceIn(0f, 1f)
        }
    }

    private fun binOf(hz: Float) = (hz * SIZE / rate).toInt().coerceIn(1, SIZE / 2 - 1)

    companion object {
        const val SIZE = 2048
        private const val RING = 1 shl 17
        private const val MASK = (RING - 1).toLong()
        private const val LOWEST_HZ = 40f
        private const val HIGHEST_HZ = 16_000f
        private const val RANGE_DB = 60f

        /** An in-place fast Fourier transform; the length has to be a power of two. */
        internal fun transform(re: FloatArray, im: FloatArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    re[i] = re[j].also { re[j] = re[i] }
                    im[i] = im[j].also { im[j] = im[i] }
                }
            }
            var length = 2
            while (length <= n) {
                val angle = -2 * PI / length
                val half = length / 2
                for (k in 0 until half) {
                    val c = cos(angle * k).toFloat()
                    val s = sin(angle * k).toFloat()
                    var i = k
                    while (i < n) {
                        val x = re[i + half] * c - im[i + half] * s
                        val y = re[i + half] * s + im[i + half] * c
                        re[i + half] = re[i] - x
                        im[i + half] = im[i] - y
                        re[i] += x
                        im[i] += y
                        i += length
                    }
                }
                length = length shl 1
            }
        }
    }
}
