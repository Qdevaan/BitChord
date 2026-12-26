package com.music.bitchord.personal.ui

import com.music.bitchord.personal.BookmarkJump
import com.music.bitchord.personal.Clips
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.SongBookmark
import com.music.bitchord.personal.SongNote
import com.music.bitchord.personal.artistKey
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.coverAccent
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** `4:05`, or `1:04:05` from an hour up. */
internal fun clock(ms: Long): String {
    val seconds = ms / 1000
    return if (seconds >= 3600) {
        "%d:%02d:%02d".format(Locale.ROOT, seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
    }
}

/** Everything that can be said about one song, on one sheet. */
@Composable
internal fun SongSheet(song: Song, actions: PersonalActions, onDismiss: () -> Unit) {
    val book by PersonalStores.songBook.state.collectAsStateWithLifecycle()
    val note = book.notes[song.videoId] ?: SongNote.of(song)
    fun edit(change: (SongNote) -> SongNote) = Personal.edit(song, change)
    val player = actions.player()
    val isCurrent = player?.currentMediaItem?.mediaId == song.videoId

    PersonalSheet(title = song.title, subtitle = song.artist, onDismiss = onDismiss) {
        Stars(note.rating) { stars -> edit { it.copy(rating = stars) } }

        Card(stringResource(R.string.personal_tags)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val known = book.tags
                if (known.isNotEmpty()) {
                    Pills(options = known, label = { it }, selected = { it in note.tags }) { tag ->
                        edit { it.copy(tags = if (tag in it.tags) it.tags - tag else it.tags + tag) }
                    }
                }
                var typed by remember { mutableStateOf("") }
                Field(
                    value = typed,
                    placeholder = stringResource(R.string.personal_new_tag),
                    onDone = {
                        val tag = typed.trim().take(MAX_TAG)
                        if (tag.isNotEmpty()) {
                            // Under the spelling it already has, if it has one.
                            val spelt = known.firstOrNull { it.equals(tag, ignoreCase = true) } ?: tag
                            edit { if (spelt in it.tags) it else it.copy(tags = it.tags + spelt) }
                        }
                        typed = ""
                    },
                ) { typed = it }
            }
        }

        Card(stringResource(R.string.personal_when_to_play)) {
            ToggleRow(
                title = stringResource(R.string.personal_never_play),
                subtitle = stringResource(R.string.personal_never_play_subtitle),
                checked = note.never,
            ) { on -> edit { it.copy(never = on) } }
            val snoozed = note.snoozedUntil > System.currentTimeMillis()
            ToggleRow(
                title = pluralStringResource(R.plurals.personal_snooze, SNOOZE_DAYS, SNOOZE_DAYS),
                subtitle = if (snoozed) {
                    stringResource(
                        R.string.personal_snoozed_until,
                        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(note.snoozedUntil)),
                    )
                } else {
                    null
                },
                checked = snoozed,
            ) { on ->
                edit { it.copy(snoozedUntil = if (on) System.currentTimeMillis() + SNOOZE_DAYS * DAY_MS else 0L) }
            }
            ToggleRow(
                title = stringResource(R.string.personal_untaught),
                subtitle = stringResource(R.string.personal_untaught_subtitle),
                checked = note.untaught,
            ) { on -> edit { it.copy(untaught = on) } }
            if (song.isVideo) {
                val clips by PersonalStores.clips.state.collectAsStateWithLifecycle()
                ToggleRow(
                    title = stringResource(R.string.personal_video_apart),
                    subtitle = stringResource(R.string.personal_video_apart_subtitle),
                    checked = song.videoId in clips.clips,
                ) { on -> Clips.count(song, asMusic = !on) }
            }
            val artists = remember(song) {
                song.artists.map { it.name }.ifEmpty { listOf(song.artist) }.filter { it.isNotBlank() }.distinct()
            }
            artists.forEach { name ->
                ToggleRow(
                    title = stringResource(R.string.personal_never_play_artist, name),
                    checked = artistKey(name) in book.blockedArtists,
                ) { on -> PersonalStores.songBook.update { it.withArtistBlocked(name, on) } }
            }
        }

        Card(stringResource(R.string.personal_how_it_plays)) {
            ValueSlider(
                title = stringResource(R.string.personal_song_volume),
                value = note.gainDb,
                range = -Personal.MAX_GAIN_DB..Personal.MAX_GAIN_DB,
                label = if (note.gainDb == 0f) {
                    stringResource(R.string.personal_unchanged)
                } else {
                    "%+.0f dB".format(Locale.ROOT, note.gainDb)
                },
            ) { db -> edit { it.copy(gainDb = db.roundToInt().toFloat()) } }
            ValueSlider(
                title = stringResource(R.string.personal_song_speed),
                value = note.speed,
                range = 0.5f..2f,
                label = if (note.speed == 1f) {
                    stringResource(R.string.personal_unchanged)
                } else {
                    "%.2f×".format(Locale.ROOT, note.speed)
                },
            ) { speed -> edit { it.copy(speed = (speed * 20).roundToInt() / 20f) } }

            val length = player?.duration?.takeIf { isCurrent && it > 0 } ?: song.durationMillis()
            if (length > MIN_TRIM_MS * 2) {
                ValueSlider(
                    title = stringResource(R.string.personal_song_start),
                    value = note.startMs.toFloat(),
                    range = 0f..length.toFloat(),
                    label = if (note.startMs == 0L) stringResource(R.string.personal_unchanged) else clock(note.startMs),
                ) { at ->
                    val end = if (note.endMs > 0L) note.endMs else length
                    edit { it.copy(startMs = (at.toLong() / 1000 * 1000).coerceIn(0L, end - MIN_TRIM_MS)) }
                }
                ValueSlider(
                    title = stringResource(R.string.personal_song_end),
                    value = (if (note.endMs > 0L) note.endMs else length).toFloat(),
                    range = 0f..length.toFloat(),
                    label = if (note.endMs == 0L) stringResource(R.string.personal_unchanged) else clock(note.endMs),
                ) { at ->
                    val end = (at.toLong() / 1000 * 1000).coerceAtLeast(note.startMs + MIN_TRIM_MS)
                    edit { it.copy(endMs = if (end >= length - 1000) 0L else end) }
                }
                if (isCurrent) {
                    Row(
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Pill(stringResource(R.string.personal_start_here), selected = false) {
                            val now = player?.currentPosition ?: 0L
                            val end = if (note.endMs > 0L) note.endMs else length
                            edit { it.copy(startMs = now.coerceIn(0L, end - MIN_TRIM_MS)) }
                        }
                        Pill(stringResource(R.string.personal_end_here), selected = false) {
                            val now = player?.currentPosition ?: 0L
                            edit { it.copy(endMs = now.coerceAtLeast(note.startMs + MIN_TRIM_MS)) }
                        }
                    }
                }
            }
            if (note.changesSound) {
                LinkRow(stringResource(R.string.personal_song_reset), chevron = false, danger = true) {
                    edit { it.copy(gainDb = 0f, speed = 1f, startMs = 0L, endMs = 0L) }
                }
            }
        }

        Card {
            LinkRow(stringResource(R.string.personal_credits), stringResource(R.string.personal_credits_subtitle), SfIcons.Groups) {
                PersonalSheets.open(PersonalSheetKind.Credits(song))
            }
            if (song.localUri == null && song.videoId.length == 11) {
                val context = LocalContext.current
                LinkRow(stringResource(R.string.personal_share_any), stringResource(R.string.personal_share_any_subtitle), SfIcons.Share, chevron = false) {
                    shareAnywhere(context, song)
                }
            }
        }

        if (isCurrent || note.bookmarks.isNotEmpty()) {
            Card(stringResource(R.string.personal_bookmarks)) {
                note.bookmarks.forEach { mark ->
                    LinkRow(
                        title = clock(mark.ms),
                        subtitle = mark.name,
                        icon = SfIcons.Pin,
                        trailing = {
                            Icon(
                                SfIcons.Close,
                                contentDescription = stringResource(R.string.personal_remove),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { edit { it.copy(bookmarks = it.bookmarks - mark) } }
                                    .padding(12.dp)
                                    .size(16.dp),
                            )
                        },
                        onClick = {
                            if (isCurrent) {
                                player?.seekTo(mark.ms)
                            } else {
                                BookmarkJump.request(song.videoId, mark.ms)
                                actions.play(listOf(song), 0, song.title)
                            }
                        },
                    )
                }
                if (isCurrent) {
                    LinkRow(stringResource(R.string.personal_bookmark_here), icon = SfIcons.Add, chevron = false) {
                        val at = player?.currentPosition ?: 0L
                        edit { it.copy(bookmarks = (it.bookmarks + SongBookmark(at)).distinctBy { b -> b.ms }.sortedBy { b -> b.ms }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stars(rating: Int, onRate: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        (1..5).forEach { star ->
            Icon(
                if (star <= rating) SfIcons.StarFill else SfIcons.Star,
                contentDescription = pluralStringResource(R.plurals.personal_stars, star, star),
                tint = if (star <= rating) coverAccent() else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    // A second tap on the last star takes the rating off.
                    .clickable { onRate(if (star == rating) 0 else star) }
                    .padding(12.dp)
                    .size(30.dp),
            )
        }
    }
}

private const val MAX_TAG = 30
private const val SNOOZE_DAYS = 30
private const val DAY_MS = 86_400_000L
private const val MIN_TRIM_MS = 5_000L
