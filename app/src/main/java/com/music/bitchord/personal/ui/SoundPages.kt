package com.music.bitchord.personal.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.personal.BandShape
import com.music.bitchord.personal.HeadphoneList
import com.music.bitchord.personal.HeadphoneStore
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalSound
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.SoundBand
import com.music.bitchord.personal.SoundCurve
import com.music.bitchord.playback.AudioOutputStatus
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.navigation.AppRoute
import com.music.bitchord.ui.theme.coverAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/** A way of playing everything: how fast, how high, and in how large a room. */
private enum class Mood(val label: Int, val speed: Float, val reverb: Float) {
    NORMAL(R.string.personal_sound_normal, 1f, 0f),
    SLOWED(R.string.personal_sound_slowed, 0.85f, 0.45f),
    SPED_UP(R.string.personal_sound_sped, 1.25f, 0f),
    ;

    /** As a record or tape played at this speed would have it, to a tenth of a semitone. */
    val pitch: Float get() = (12 * log2(speed) * 10).roundToInt() / 10f
}

/** Speed, pitch, room and what headphones need, and which device they are for. */
@Composable
internal fun SoundPage(actions: PersonalActions, contentPadding: PaddingValues) {
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    val speed by AppSettings.playbackSpeed.collectAsStateWithLifecycle()
    val device by PersonalSound.device.collectAsStateWithLifecycle()
    val output by AudioOutputStatus.current.collectAsStateWithLifecycle()
    var fine by rememberSaveable { mutableStateOf(false) }
    PersonalList(contentPadding) {
        if (!output.dspAvailable) {
            item(key = "untouched") { Note(stringResource(R.string.personal_sound_untouched)) }
        }
        item(key = "moods") {
            Card(stringResource(R.string.personal_sound_mood)) {
                Pills(
                    options = Mood.entries,
                    label = { stringResource(it.label) },
                    selected = { abs(it.speed - speed) < 0.01f && abs(it.pitch - prefs.pitchSemitones) < 0.05f && abs(it.reverb - prefs.reverb) < 0.01f },
                    modifier = Modifier.padding(16.dp),
                ) { mood ->
                    AppSettings.setPlaybackSpeed(mood.speed)
                    Personal.editPrefs { it.copy(pitchSemitones = mood.pitch, reverb = mood.reverb) }
                }
                if (fine) {
                    ValueSlider(
                        stringResource(R.string.personal_song_speed), speed, 0.5f..2f, "%.2f×".format(Locale.ROOT, speed),
                    ) { AppSettings.setPlaybackSpeed((it * 20).roundToInt() / 20f) }
                    ValueSlider(
                        stringResource(R.string.personal_sound_pitch), prefs.pitchSemitones, -12f..12f,
                        if (prefs.pitchSemitones == 0f) {
                            stringResource(R.string.personal_unchanged)
                        } else {
                            stringResource(R.string.personal_sound_semitones, "%+.1f".format(Locale.ROOT, prefs.pitchSemitones))
                        },
                    ) { value -> Personal.editPrefs { it.copy(pitchSemitones = (value * 2).roundToInt() / 2f) } }
                    ValueSlider(
                        stringResource(R.string.personal_sound_reverb), prefs.reverb, 0f..1f, percent(prefs.reverb),
                    ) { value -> Personal.editPrefs { it.copy(reverb = (value * 20).roundToInt() / 20f) } }
                }
                FineTune(fine) { fine = it }
            }
        }
        item(key = "headphones") {
            Card(stringResource(R.string.personal_sound_headphones)) {
                LinkRow(
                    stringResource(R.string.personal_curves),
                    stringResource(R.string.personal_curves_subtitle),
                    SfIcons.Sliders,
                    value = prefs.curve,
                ) { actions.open(AppRoute.Personal(PersonalPage.CURVES)) }
                if (fine) {
                    ValueSlider(
                        stringResource(R.string.personal_sound_crossfeed), prefs.crossfeed, 0f..1f, percent(prefs.crossfeed),
                    ) { value -> Personal.editPrefs { it.copy(crossfeed = (value * 20).roundToInt() / 20f) } }
                    Note(stringResource(R.string.personal_sound_crossfeed_subtitle), Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp))
                    ToggleRow(
                        stringResource(R.string.personal_sound_mono),
                        stringResource(R.string.personal_sound_mono_subtitle),
                        prefs.mono,
                    ) { on -> Personal.editPrefs { it.copy(mono = on) } }
                }
            }
        }
        item(key = "more") {
            Card {
                LinkRow(stringResource(R.string.equalizer), icon = SfIcons.Tune) { actions.open(AppRoute.Equalizer) }
                LinkRow(stringResource(R.string.personal_visualizer), icon = SfIcons.Waves) {
                    actions.open(AppRoute.Personal(PersonalPage.VISUALIZER))
                }
            }
        }
        if (fine || device != null || prefs.devices.isNotEmpty()) item(key = "device") {
            Card(stringResource(R.string.personal_sound_devices)) {
                device?.let { name ->
                    ToggleRow(
                        stringResource(R.string.personal_sound_own, name),
                        stringResource(R.string.personal_sound_own_subtitle),
                        name in prefs.devices,
                    ) { PersonalSound.remember(name, it) }
                }
                prefs.devices.keys.filter { it != device }.sorted().forEach { name ->
                    LinkRow(name, icon = SfIcons.Bluetooth, value = stringResource(R.string.personal_remove), chevron = false) {
                        PersonalSound.remember(name, false)
                    }
                }
                if (device == null && prefs.devices.isEmpty()) {
                    Note(stringResource(R.string.personal_sound_no_device), Modifier.padding(14.dp))
                }
            }
        }
    }
}

private fun percent(share: Float) = "${(share * 100).roundToInt()}%"

/** Corrections for headphones, and parametric equalizers of the listener's own. */
@Composable
internal fun CurvesPage(actions: PersonalActions, contentPadding: PaddingValues) {
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<HeadphoneList?>(null) }
    var failed by remember { mutableStateOf(false) }
    var fetching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val own = stringResource(R.string.personal_curve_own)
    LaunchedEffect(query.isNotBlank()) {
        if (query.isBlank() || list != null) return@LaunchedEffect
        HeadphoneStore.list().onSuccess { list = it; failed = false }.onFailure { failed = true }
    }
    var found by remember { mutableStateOf(emptyList<com.music.bitchord.personal.Headphones>()) }
    LaunchedEffect(query, list) {
        delay(150)
        found = withContext(Dispatchers.Default) { list?.find(query).orEmpty() }
    }
    fun use(curve: SoundCurve) = Personal.editPrefs { it.withCurve(curve) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val read = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().take(MAX_FILE).toByteArray().decodeToString() }
                    val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.removeSuffix(" ParametricEQ")
                    SoundCurve.parse(name?.takeIf { it.isNotBlank() } ?: own, text.orEmpty())
                }.getOrNull()
            }
            failed = read == null
            read?.let(::use)
        }
    }

    PersonalList(contentPadding) {
        item(key = "using") {
            Card {
                LinkRow(
                    stringResource(R.string.personal_curve_none),
                    icon = if (prefs.curve == null) SfIcons.Check else SfIcons.Close,
                    chevron = false,
                ) { Personal.editPrefs { it.copy(curve = null) } }
                prefs.curves.forEach { curve ->
                    LinkRow(
                        curve.name,
                        icon = if (curve.name == prefs.curve) SfIcons.Check else SfIcons.Sliders,
                        trailing = {
                            Pill(stringResource(R.string.personal_edit), selected = false) {
                                actions.open(AppRoute.Personal(PersonalPage.CURVE, curve.name))
                            }
                        },
                    ) { Personal.editPrefs { it.copy(curve = curve.name) } }
                }
            }
        }
        item(key = "find") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(query, stringResource(R.string.personal_curve_find)) { query = it }
                Note(
                    stringResource(
                        when {
                            failed -> R.string.personal_curve_failed
                            query.isNotBlank() && list != null && found.isEmpty() -> R.string.personal_curve_not_found
                            else -> R.string.personal_curve_find_subtitle
                        },
                    ),
                )
                if (fetching || (query.isNotBlank() && list == null && !failed)) CircularProgressIndicator(color = coverAccent())
            }
        }
        if (query.isNotBlank() && found.isNotEmpty()) {
            item(key = "found") {
                Card {
                    found.forEach { entry ->
                        LinkRow(
                            entry.name,
                            stringResource(R.string.personal_curve_by, entry.by),
                            chevron = false,
                        ) {
                            if (fetching) return@LinkRow
                            fetching = true
                            scope.launch {
                                HeadphoneStore.curve(entry).onSuccess {
                                    use(it)
                                    query = ""
                                    failed = false
                                }.onFailure { failed = true }
                                fetching = false
                            }
                        }
                    }
                }
            }
        }
        item(key = "make") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(stringResource(R.string.personal_curve_make), Modifier.weight(1f), quiet = true) {
                    val name = freeName(own, prefs.curves.map { it.name })
                    use(SoundCurve(name, bands = START.map { SoundBand(it.second, it.first) }))
                    actions.open(AppRoute.Personal(PersonalPage.CURVE, name))
                }
                BigButton(stringResource(R.string.personal_curve_file), Modifier.weight(1f), quiet = true) {
                    picker.launch(arrayOf("text/*", "application/octet-stream"))
                }
            }
        }
    }
}

private fun freeName(wish: String, taken: List<String>): String =
    if (wish !in taken) wish else generateSequence(2) { it + 1 }.map { "$wish $it" }.first { it !in taken }

/** One parametric equalizer, filter by filter, with its curve drawn over them. */
@Composable
internal fun CurvePage(name: String, onBack: () -> Unit, contentPadding: PaddingValues) {
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    val curve = prefs.curves.firstOrNull { it.name == name } ?: return
    fun edit(change: (List<SoundBand>) -> List<SoundBand>) = Personal.editPrefs { now ->
        val old = now.curves.firstOrNull { it.name == name } ?: return@editPrefs now
        now.withCurve(old.copy(bands = change(old.bands)).levelled())
    }
    PersonalList(contentPadding) {
        item(key = "shape") { Card { CurvePlot(curve) } }
        curve.bands.forEachIndexed { index, band ->
            fun set(change: (SoundBand) -> SoundBand) = edit { bands -> bands.mapIndexed { i, b -> if (i == index) change(b) else b } }
            item(key = "band:$index") {
                Card {
                    Pills(
                        options = BandShape.entries,
                        label = { stringResource(it.label) },
                        selected = { it == band.shape },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                    ) { shape -> set { it.copy(shape = shape) } }
                    ValueSlider(
                        stringResource(R.string.personal_curve_hz),
                        log10(band.hz),
                        log10(20f)..log10(20_000f),
                        if (band.hz >= 1000) "%.1f kHz".format(Locale.ROOT, band.hz / 1000) else "${band.hz.roundToInt()} Hz",
                    ) { value -> set { it.copy(hz = 10f.pow(value).roundToInt().toFloat()) } }
                    ValueSlider(
                        stringResource(R.string.personal_curve_gain), band.gainDb, -12f..12f, "%+.1f dB".format(Locale.ROOT, band.gainDb),
                    ) { value -> set { it.copy(gainDb = (value * 2).roundToInt() / 2f) } }
                    ValueSlider(
                        stringResource(R.string.personal_curve_q), log2(band.q), log2(0.3f)..log2(10f), "%.1f".format(Locale.ROOT, band.q),
                    ) { value -> set { it.copy(q = 2f.pow(value)) } }
                    LinkRow(stringResource(R.string.personal_remove), icon = SfIcons.Trash, chevron = false, danger = true) {
                        edit { bands -> bands.filterIndexed { i, _ -> i != index } }
                    }
                }
            }
        }
        item(key = "more") {
            Card {
                if (curve.bands.size < SoundCurve.MAX_BANDS) {
                    LinkRow(stringResource(R.string.personal_curve_add), icon = SfIcons.Add, chevron = false) { edit { it + SoundBand() } }
                }
                LinkRow(stringResource(R.string.personal_curve_delete), icon = SfIcons.Trash, chevron = false, danger = true) {
                    onBack()
                    Personal.editPrefs { now ->
                        now.copy(curves = now.curves.filterNot { it.name == name }, curve = now.curve.takeIf { it != name })
                    }
                }
            }
        }
    }
}

private val BandShape.label: Int
    get() = when (this) {
        BandShape.BELL -> R.string.personal_curve_bell
        BandShape.LOW_SHELF -> R.string.personal_curve_low
        BandShape.HIGH_SHELF -> R.string.personal_curve_high
    }

/** What the filters do together, 20 Hz to 20 kHz, 15 dB either way. */
@Composable
private fun CurvePlot(curve: SoundCurve) {
    val accent = coverAccent()
    val line = MaterialTheme.colorScheme.outline
    val gains = remember(curve) { SoundCurve.PROBES.map { curve.gainAt(it) - curve.preampDb } }
    Canvas(Modifier.fillMaxWidth().height(170.dp).padding(16.dp)) {
        fun y(db: Float) = size.height * (0.5f - (db / 30f).coerceIn(-0.5f, 0.5f))
        for (db in listOf(-10f, 0f, 10f)) {
            drawLine(line.copy(alpha = if (db == 0f) 1f else 0.4f), Offset(0f, y(db)), Offset(size.width, y(db)), 1.dp.toPx())
        }
        val path = Path()
        gains.forEachIndexed { index, db ->
            val x = size.width * index / gains.lastIndex
            if (index == 0) path.moveTo(x, y(db)) else path.lineTo(x, y(db))
        }
        drawPath(path, accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
}

private const val MAX_FILE = 64 * 1024
private val START = listOf(
    80f to BandShape.LOW_SHELF, 250f to BandShape.BELL, 1000f to BandShape.BELL, 4000f to BandShape.BELL, 10_000f to BandShape.HIGH_SHELF,
)
