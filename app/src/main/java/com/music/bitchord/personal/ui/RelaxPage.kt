package com.music.bitchord.personal.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.Relax
import com.music.bitchord.personal.RelaxSound
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** A blend of sounds to sleep or work to, under the music or alone. */
@Composable
internal fun RelaxPage(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    val playing by Relax.playing.collectAsStateWithLifecycle()
    val endsAt by Relax.endsAt.collectAsStateWithLifecycle()
    var minutes by rememberSaveable { mutableIntStateOf(0) }
    val left by produceState<Int?>(null, endsAt) {
        val end = endsAt
        value = null
        while (end != null) {
            value = ((end - SystemClock.elapsedRealtime()) / 60_000).toInt() + 1
            delay(5_000)
        }
    }
    PersonalList(contentPadding) {
        item(key = "play") {
            BigButton(
                stringResource(if (playing) R.string.personal_alarm_stop else R.string.play),
                Modifier.fillMaxWidth(),
                icon = if (playing) SfIcons.Close else SfIcons.Play,
            ) {
                if (playing) {
                    Relax.stop()
                } else {
                    // Something to hear, for a first press with every slider at nought.
                    if (prefs.relax.values.none { it > 0f }) Personal.editPrefs { it.copy(relax = mapOf(RelaxSound.RAIN.name to 0.6f)) }
                    Relax.start(context, minutes)
                }
            }
        }
        item(key = "timer") {
            Card {
                ValueSlider(
                    stringResource(R.string.personal_relax_timer),
                    minutes.toFloat(),
                    0f..180f,
                    if (minutes == 0) stringResource(R.string.personal_relax_no_timer) else length(left?.takeIf { playing } ?: minutes),
                    steps = 11,
                    onDone = { if (playing) Relax.start(context, minutes) },
                ) { minutes = (it / 15).roundToInt() * 15 }
            }
        }
        item(key = "sounds") {
            Card(stringResource(R.string.personal_relax_sounds)) {
                RelaxSound.entries.forEach { sound ->
                    val level = prefs.relax[sound.name] ?: 0f
                    ValueSlider(
                        stringResource(sound.label), level, 0f..1f,
                        if (level == 0f) stringResource(R.string.personal_off) else "${(level * 100).roundToInt()}%",
                    ) { value -> Personal.editPrefs { it.copy(relax = it.relax + (sound.name to (value * 20).roundToInt() / 20f)) } }
                }
            }
        }
        item(key = "note") { Note(stringResource(R.string.personal_relax_note)) }
    }
}

private val RelaxSound.label: Int
    get() = when (this) {
        RelaxSound.RAIN -> R.string.personal_relax_rain
        RelaxSound.WAVES -> R.string.personal_relax_waves
        RelaxSound.WIND -> R.string.personal_relax_wind
        RelaxSound.FIRE -> R.string.personal_relax_fire
        RelaxSound.FAN -> R.string.personal_relax_fan
        RelaxSound.BROWN -> R.string.personal_relax_brown
        RelaxSound.PINK -> R.string.personal_relax_pink
        RelaxSound.WHITE -> R.string.personal_relax_white
    }
