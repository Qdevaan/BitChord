package com.music.bitchord.personal

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class BandShape(val code: String) { BELL("PK"), LOW_SHELF("LSC"), HIGH_SHELF("HSC") }

/** One filter of a parametric equalizer. */
@Serializable
data class SoundBand(
    val shape: BandShape = BandShape.BELL,
    val hz: Float = 1000f,
    val gainDb: Float = 0f,
    val q: Float = 1f,
)

/** A named parametric equalizer: a correction for one pair of headphones, or the listener's own. */
@Serializable
data class SoundCurve(
    val name: String,
    val preampDb: Float = 0f,
    val bands: List<SoundBand> = emptyList(),
) {
    /** What this curve does to [hz], in decibels, the make-up included. */
    fun gainAt(hz: Float, sampleRate: Int = 48_000): Float =
        preampDb + bands.sumOf { Biquad.of(it, sampleRate).gainDb(hz, sampleRate).toDouble() }.toFloat()

    /** This curve turned down just far enough that nothing it lifts can clip. */
    fun levelled(): SoundCurve {
        val flat = copy(preampDb = 0f)
        val peak = PROBES.maxOf { flat.gainAt(it) }
        return copy(preampDb = -peak.coerceAtLeast(0f))
    }

    companion object {
        const val MAX_BANDS = 20
        internal val PROBES = FloatArray(120) { 20f * 1000f.pow(it / 119f) }

        /**
         * Reads the text that AutoEq, Equalizer APO and most headphone sites
         * write: a preamp line and a line per filter. Null when there is no
         * filter in it.
         */
        fun parse(name: String, text: String): SoundCurve? {
            val preamp = PREAMP.find(text)?.groupValues?.get(1)?.number() ?: 0f
            val bands = FILTER.findAll(text).mapNotNull { found ->
                val (code, hz, gain, q) = found.destructured
                val shape = when (code.uppercase(Locale.ROOT)) {
                    "PK", "PEQ" -> BandShape.BELL
                    "LSC", "LS", "LSQ" -> BandShape.LOW_SHELF
                    "HSC", "HS", "HSQ" -> BandShape.HIGH_SHELF
                    else -> return@mapNotNull null
                }
                SoundBand(
                    shape = shape,
                    hz = (hz.number() ?: return@mapNotNull null).coerceIn(10f, 24_000f),
                    gainDb = (gain.number() ?: return@mapNotNull null).coerceIn(-30f, 30f),
                    q = (q.number() ?: 0.707f).coerceIn(0.05f, 20f),
                )
            }.take(MAX_BANDS).toList()
            return if (bands.isEmpty()) null else SoundCurve(name, preamp.coerceIn(-40f, 12f), bands)
        }

        private fun String.number(): Float? = replace(',', '.').toFloatOrNull()

        private const val NUMBER = """([-+]?\d+(?:[.,]\d+)?)"""
        private val PREAMP = Regex("""preamp:\s*$NUMBER""", RegexOption.IGNORE_CASE)
        private val FILTER = Regex(
            """filter[^:\n]*:\s*on\s+([a-z]+)\s+(?:\d+db\s+)?fc\s+$NUMBER\s*hz\s+gain\s+$NUMBER\s*db(?:\s+q\s+$NUMBER)?""",
            RegexOption.IGNORE_CASE,
        )
    }
}

/** Everything the personal stage of the sound chain is to do. Never changed in place; swapped whole. */
data class SoundTuning(
    val curve: SoundCurve? = null,
    val mono: Boolean = false,
    /** 0 to 1. */
    val crossfeed: Float = 0f,
    /** 0 to 1. */
    val reverb: Float = 0f,
) {
    val isOff: Boolean get() = curve == null && !mono && crossfeed <= 0f && reverb <= 0f
}

/** A second-order filter's numbers, after Robert Bristow-Johnson's Audio EQ Cookbook. */
internal class Biquad(val b0: Float, val b1: Float, val b2: Float, val a1: Float, val a2: Float) {

    fun gainDb(hz: Float, sampleRate: Int): Float {
        val w = 2 * PI * hz / sampleRate
        fun power(x0: Double, x1: Double, x2: Double): Double {
            val re = x0 + x1 * cos(w) + x2 * cos(2 * w)
            val im = x1 * sin(w) + x2 * sin(2 * w)
            return re * re + im * im
        }
        val top = power(b0.toDouble(), b1.toDouble(), b2.toDouble())
        val bottom = power(1.0, a1.toDouble(), a2.toDouble())
        return (10 * log10((top / bottom).coerceAtLeast(1e-12))).toFloat()
    }

    companion object {
        private val FLAT = Biquad(1f, 0f, 0f, 0f, 0f)

        fun of(band: SoundBand, sampleRate: Int): Biquad {
            // A filter at or past what this sample rate can carry has nothing left to act on.
            if (sampleRate <= 0 || band.hz >= sampleRate * 0.49f || abs(band.gainDb) < 0.01f) return FLAT
            val a = 10.0.pow(band.gainDb / 40.0)
            val w = 2 * PI * band.hz / sampleRate
            val c = cos(w)
            val alpha = sin(w) / (2 * band.q.coerceAtLeast(0.05f))
            val root = 2 * sqrt(a) * alpha
            return when (band.shape) {
                BandShape.BELL -> made(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
                BandShape.LOW_SHELF -> made(
                    a * ((a + 1) - (a - 1) * c + root),
                    2 * a * ((a - 1) - (a + 1) * c),
                    a * ((a + 1) - (a - 1) * c - root),
                    (a + 1) + (a - 1) * c + root,
                    -2 * ((a - 1) + (a + 1) * c),
                    (a + 1) + (a - 1) * c - root,
                )
                BandShape.HIGH_SHELF -> made(
                    a * ((a + 1) + (a - 1) * c + root),
                    -2 * a * ((a - 1) + (a + 1) * c),
                    a * ((a + 1) + (a - 1) * c - root),
                    (a + 1) - (a - 1) * c + root,
                    2 * ((a - 1) - (a + 1) * c),
                    (a + 1) - (a - 1) * c - root,
                )
            }
        }

        private fun made(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) = Biquad(
            (b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(), (a1 / a0).toFloat(), (a2 / a0).toFloat(),
        )
    }
}
