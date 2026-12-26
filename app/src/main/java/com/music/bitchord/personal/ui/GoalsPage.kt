package com.music.bitchord.personal.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.ListeningWeek
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.coverAccent
import kotlin.math.roundToInt

/** A daily listening goal: how far today has come, and how many days in a row it was met. */
@Composable
internal fun GoalsPage(contentPadding: PaddingValues) {
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    val goal = prefs.goalMinutes
    val week by produceState<ListeningWeek?>(null, goal) {
        value = ListeningStats.week(if (goal > 0) goal * 60_000L else null)
    }
    PersonalList(contentPadding) {
        item(key = "today") {
            val today = (week?.days?.lastOrNull()?.ms ?: 0L) / 60_000
            Ring(share = if (goal > 0) today.toFloat() / goal else 0f) {
                Text(
                    length(today.toInt()),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    if (goal > 0) stringResource(R.string.personal_goal_of, length(goal)) else stringResource(R.string.personal_goal_today),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "goal") {
            Card {
                ValueSlider(
                    title = stringResource(R.string.personal_goal),
                    value = goal.toFloat(),
                    range = 0f..240f,
                    steps = 15,
                    label = if (goal == 0) stringResource(R.string.personal_goal_none) else length(goal),
                ) { minutes -> Personal.editPrefs { it.copy(goalMinutes = (minutes / 15).roundToInt() * 15) } }
            }
        }
        val streak = week?.streak ?: 0
        item(key = "streak") {
            Card(stringResource(R.string.personal_last_days)) {
                LinkRow(
                    title = if (streak == 0) {
                        stringResource(R.string.personal_streak_none)
                    } else {
                        pluralStringResource(R.plurals.personal_streak, streak, streak)
                    },
                    icon = SfIcons.StarFill,
                    onClick = null,
                )
                week?.days?.asReversed()?.forEach { day ->
                    val minutes = (day.ms / 60_000).toInt()
                    LinkRow(
                        title = day.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, java.util.Locale.getDefault()),
                        icon = if (goal in 1..minutes) SfIcons.Check else SfIcons.Clock,
                        value = length(minutes),
                        onClick = null,
                    )
                }
            }
        }
    }
}

@Composable
private fun Ring(share: Float, content: @Composable () -> Unit) {
    val shown by animateFloatAsState(share.coerceIn(0f, 1f), label = "goal")
    val accent = coverAccent()
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val width = 16.dp.toPx()
                val at = Offset(width / 2, width / 2)
                val arc = Size(size.width - width, size.height - width)
                drawArc(track, 0f, 360f, false, at, arc, style = Stroke(width))
                if (shown > 0f) drawArc(accent, -90f, 360f * shown, false, at, arc, style = Stroke(width, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
        }
    }
}
