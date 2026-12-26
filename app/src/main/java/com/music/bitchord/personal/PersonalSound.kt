package com.music.bitchord.personal

import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.EqualizerMode
import com.music.bitchord.playback.AudioOutputStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/** Keeps the players' personal stage on what the listener chose, and each device on its own sound. */
object PersonalSound {
    /** The headphones, speaker or car playing now, by name. */
    val device = MutableStateFlow<String?>(null)

    fun start(scope: CoroutineScope) {
        scope.launch {
            PersonalStores.prefs.state.map { it.tuning }.distinctUntilChanged().collect { PersonalSoundProcessor.target = it }
        }
        scope.launch(Dispatchers.Main) {
            AudioOutputStatus.current.map { it.deviceName }.distinctUntilChanged().collectLatest { name ->
                // A route that is only passed through on the way to another is not worth a change of sound.
                delay(SETTLE_MS)
                device.value = name
                Personal.prefs.devices[name]?.let(::apply)
                // From here on, what is changed while this device plays is its sound.
                merge<Any>(
                    AppSettings.equalizerEnabled, AppSettings.equalizerMode, AppSettings.equalizerToneX,
                    AppSettings.equalizerToneY, AppSettings.equalizerFocused, AppSettings.equalizerBalance,
                    AppSettings.equalizerBands, PersonalStores.prefs.state,
                ).map { snapshot() }.distinctUntilChanged().collect { now ->
                    Personal.editPrefs { prefs ->
                        if (name in prefs.devices && prefs.devices[name] != now) {
                            prefs.copy(devices = prefs.devices + (name to now))
                        } else {
                            prefs
                        }
                    }
                }
            }
        }
    }

    /** Has the device playing now keep a sound of its own, or share the common one again. */
    fun remember(name: String, on: Boolean) = Personal.editPrefs {
        it.copy(devices = if (on) it.devices + (name to snapshot()) else it.devices - name)
    }

    private fun snapshot(): DeviceSound {
        val prefs = Personal.prefs
        return DeviceSound(
            equalizer = AppSettings.equalizerEnabled.value,
            mode = AppSettings.equalizerMode.value.name,
            toneX = AppSettings.equalizerToneX.value,
            toneY = AppSettings.equalizerToneY.value,
            focused = AppSettings.equalizerFocused.value,
            balance = AppSettings.equalizerBalance.value,
            bands = AppSettings.equalizerBands.value,
            curve = prefs.curve,
            mono = prefs.mono,
            crossfeed = prefs.crossfeed,
        )
    }

    private fun apply(sound: DeviceSound) {
        EqualizerMode.entries.firstOrNull { it.name == sound.mode }?.let(AppSettings::setEqualizerMode)
        AppSettings.setEqualizerTone(sound.toneX, sound.toneY)
        AppSettings.setEqualizerFocused(sound.focused)
        AppSettings.setEqualizerBalance(sound.balance)
        AppSettings.setEqualizerBands(sound.bands)
        AppSettings.setEqualizerEnabled(sound.equalizer)
        Personal.editPrefs { it.copy(curve = sound.curve, mono = sound.mono, crossfeed = sound.crossfeed) }
    }

    private const val SETTLE_MS = 400L
}
