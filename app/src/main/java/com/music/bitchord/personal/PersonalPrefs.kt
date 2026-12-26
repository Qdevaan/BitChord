package com.music.bitchord.personal

import kotlinx.serialization.Serializable

/** The personal build's own choices, apart from the original's settings. */
@Serializable
data class PersonalPrefs(
    /** Songs marked explicit are left out of queues and lists. */
    val hideExplicit: Boolean = false,
    /** Shuffle spreads artists out and holds back what was just heard. */
    val smartShuffle: Boolean = true,
    /** Genres left out of suggestions, lower case. */
    val mutedGenres: Set<String> = emptySet(),
    /** Minutes of listening a day to aim for, or 0 for no goal. */
    val goalMinutes: Int = 0,
    val pitchSemitones: Float = 0f,
    /** 0 to 1. */
    val reverb: Float = 0f,
    val mono: Boolean = false,
    /** 0 to 1: how much of each side is let through to the other ear. */
    val crossfeed: Float = 0f,
    /** Headphone corrections found, read from files or made by hand. */
    val curves: List<SoundCurve> = emptyList(),
    /** The name of the one in use, or null for none. */
    val curve: String? = null,
    val djVoice: Boolean = false,
    val alarm: WakeAlarm = WakeAlarm(),
    val devices: Map<String, DeviceSound> = emptyMap(),
    /** Downloads the most played songs by itself, this many, or 0 for off. */
    val smartDownloads: Int = 0,
    val quizBest: Int = 0,
    /** The sleep and focus sounds, by name, 0 to 1 each. */
    val relax: Map<String, Float> = emptyMap(),
    /** The pages at the front of the You tab, by the names they have there. */
    val youTiles: List<String> = listOf("HISTORY", "SOUND", "ALARM", "DRIVE"),
    /** Videos are only heard, with the cover in the picture's place. */
    val videoAsAudio: Boolean = false,
    /** A video that is playing goes on in a small window when the app is left. */
    val floatVideo: Boolean = true,
) {
    val tuning: SoundTuning
        get() = SoundTuning(curves.firstOrNull { it.name == curve }, mono, crossfeed, reverb)

    /** [made] in place of the curve called [old], and in use. */
    fun withCurve(made: SoundCurve, old: String? = made.name): PersonalPrefs = copy(
        curves = if (curves.any { it.name == old }) {
            curves.map { if (it.name == old) made else it }
        } else {
            curves + made
        },
        curve = made.name,
    )
}

/** The wake-up alarm. [days] are ISO weekdays, 1 for Monday; none means the next time only. */
@Serializable
data class WakeAlarm(
    val on: Boolean = false,
    val hour: Int = 7,
    val minute: Int = 0,
    val days: Set<Int> = setOf(1, 2, 3, 4, 5),
    /** A page to play, as its browse id, or null for the last queue. */
    val browseId: String? = null,
    val title: String = "",
    /** Seconds the volume takes to come up. */
    val rampSeconds: Int = 60,
    /** Where it comes up to, 0 to 1 of the phone's music volume. */
    val volume: Float = 0.6f,
)

/** How one pair of headphones, a car or a speaker is to sound: everything the sound pages set. */
@Serializable
data class DeviceSound(
    val equalizer: Boolean = false,
    val mode: String = "",
    val toneX: Int = 0,
    val toneY: Int = 0,
    val focused: Boolean = false,
    val balance: Float = 0f,
    val bands: List<Float> = emptyList(),
    val curve: String? = null,
    val mono: Boolean = false,
    val crossfeed: Float = 0f,
)
