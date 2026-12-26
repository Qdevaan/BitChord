package com.music.bitchord.personal.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.PlaylistSongs
import com.music.bitchord.personal.SmartList
import com.music.bitchord.personal.SmartPages
import com.music.bitchord.personal.SmartPlaylists
import com.music.bitchord.personal.WakeAlarm
import com.music.bitchord.personal.WakeAlarmService
import com.music.bitchord.personal.WakeAlarms
import com.music.bitchord.personal.next
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.icons.SfIcons
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** One alarm that wakes with music. */
@Composable
internal fun AlarmPage(playlists: LibraryPlaylists, contentPadding: PaddingValues) {
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    val alarm = prefs.alarm
    val context = LocalContext.current
    val asks = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun change(edit: (WakeAlarm) -> WakeAlarm) {
        Personal.editPrefs { it.copy(alarm = edit(it.alarm)) }
        WakeAlarms.schedule(context)
    }
    fun switch(on: Boolean) {
        change { it.copy(on = on) }
        // The Stop button lives in a notification.
        if (on && Build.VERSION.SDK_INT >= 33) asks.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    PersonalList(contentPadding) {
        item(key = "time") {
            Card {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            TimePickerDialog(
                                context,
                                { _, hour, minute -> change { it.copy(hour = hour, minute = minute, on = true) } },
                                alarm.hour, alarm.minute, DateFormat.is24HourFormat(context),
                            ).show()
                        }
                        .padding(20.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            clockTime(alarm.hour, alarm.minute),
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val next = alarm.next(LocalDateTime.now())
                        Text(
                            if (next == null) {
                                stringResource(R.string.personal_alarm_off)
                            } else {
                                DateUtils.getRelativeDateTimeString(
                                    context,
                                    next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                                    DateUtils.DAY_IN_MILLIS, DateUtils.WEEK_IN_MILLIS, 0,
                                ).toString()
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IosSwitch(checked = alarm.on, onCheckedChange = ::switch)
                }
                val locale = Locale.getDefault()
                Pills(
                    options = DayOfWeek.entries,
                    label = { it.getDisplayName(TextStyle.SHORT_STANDALONE, locale) },
                    selected = { it.value in alarm.days },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) { day -> change { it.copy(days = if (day.value in it.days) it.days - day.value else it.days + day.value) } }
                if (alarm.days.isEmpty()) Note(stringResource(R.string.personal_alarm_once), Modifier.padding(start = 12.dp, bottom = 14.dp))
            }
        }
        item(key = "how") {
            Card {
                ValueSlider(
                    stringResource(R.string.personal_alarm_volume), alarm.volume, 0.1f..1f, "${(alarm.volume * 100).roundToInt()}%",
                ) { value -> Personal.editPrefs { it.copy(alarm = it.alarm.copy(volume = (value * 20).roundToInt() / 20f)) } }
                ValueSlider(
                    stringResource(R.string.personal_alarm_ramp), alarm.rampSeconds.toFloat(), 10f..300f,
                    if (alarm.rampSeconds < 60) {
                        stringResource(R.string.personal_seconds, alarm.rampSeconds)
                    } else {
                        clock(alarm.rampSeconds * 1000L)
                    },
                ) { value -> Personal.editPrefs { it.copy(alarm = it.alarm.copy(rampSeconds = (value / 10).roundToInt() * 10)) } }
                LinkRow(stringResource(R.string.personal_alarm_try), stringResource(R.string.personal_alarm_try_subtitle), SfIcons.Play, chevron = false) {
                    ContextCompat.startForegroundService(
                        context, Intent(context, WakeAlarmService::class.java).setAction(WakeAlarmService.ACTION_RING),
                    )
                }
            }
        }
        item(key = "music") {
            val last = stringResource(R.string.personal_alarm_last)
            val downloads = stringResource(R.string.downloads)
            val options = listOf<Pair<String?, String>>(null to last, PlaylistSongs.DOWNLOADS to downloads) +
                listOf(SmartList.NOW, SmartList.FAVOURITES, SmartList.TOP_RATED).map {
                    SmartPlaylists.browseId(it) to stringResource(if (it == SmartList.NOW) R.string.personal_shortcut_now else SmartPages.title(it))
                } + playlists.items.mapNotNull { item -> item.browseId?.let { it to item.title } }
            Card(stringResource(R.string.personal_alarm_music)) {
                options.forEach { (id, title) ->
                    LinkRow(title, icon = if (id == alarm.browseId) SfIcons.Check else SfIcons.MusicNote, chevron = false) {
                        change { it.copy(browseId = id, title = if (id == null) "" else title) }
                    }
                }
            }
        }
        item(key = "note") { Note(stringResource(R.string.personal_alarm_note)) }
    }
}

@Composable
private fun clockTime(hour: Int, minute: Int): String {
    val context = LocalContext.current
    return remember(hour, minute) {
        val at = LocalDateTime.now().with(LocalTime.of(hour, minute)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        DateFormat.getTimeFormat(context).format(at)
    }
}
