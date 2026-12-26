package com.music.bitchord.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.personal.Clips
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.SongBookmark
import com.music.bitchord.personal.SongPreview
import com.music.bitchord.playback.MusicOnlyPlayback
import com.music.bitchord.ui.theme.coverAccent

/**
 * What a video is steered by, under its picture or its cover: watching or
 * only listening, and for a clip steps of ten seconds and its chapters.
 */
@Composable
internal fun VideoStrip(song: Song, modifier: Modifier = Modifier) {
    if (!MusicOnlyPlayback.offersPicture(song.videoId)) return
    val prefs by PersonalStores.prefs.state.collectAsStateWithLifecycle()
    val book by PersonalStores.clips.state.collectAsStateWithLifecycle()
    val clip = song.videoId in book.clips
    val chapters by produceState(emptyList<SongBookmark>(), song.videoId, clip) {
        value = if (clip) Clips.chaptersOf(song.videoId) else emptyList()
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .padding(4.dp),
    ) {
        Way(Icons.Rounded.Videocam, stringResource(R.string.personal_video_video), !prefs.videoAsAudio) { MusicOnlyPlayback.hidePicture(false) }
        Way(Icons.Rounded.Headphones, stringResource(R.string.personal_video_audio), prefs.videoAsAudio) { MusicOnlyPlayback.hidePicture(true) }
        if (clip) {
            Tool(Icons.Rounded.Replay10, stringResource(R.string.personal_video_back)) { step(-STEP_MS) }
            Tool(Icons.Rounded.Forward10, stringResource(R.string.personal_video_ahead)) { step(STEP_MS) }
        }
        if (chapters.isNotEmpty()) {
            Tool(Icons.AutoMirrored.Rounded.FormatListBulleted, stringResource(R.string.personal_video_chapters)) {
                PersonalSheets.open(PersonalSheetKind.Chapters(song))
            }
        }
    }
}

private fun step(by: Long) {
    val player = SongPreview.main ?: return
    val end = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
    player.seekTo((player.currentPosition + by).coerceIn(0L, end))
}

/** One side of the Video / Audio switch. */
@Composable
private fun Way(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val ink = if (on) Color.Black else Color.White
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(TALL)
            .clip(CircleShape)
            .background(if (on) Color.White else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = on }
            .padding(horizontal = 12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
    }
}

@Composable
private fun Tool(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(width = 42.dp, height = TALL).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** The chapters of a clip, the one playing marked; one tapped is gone to. */
@Composable
internal fun ChaptersSheet(song: Song, actions: PersonalActions, onDismiss: () -> Unit) {
    val chapters by produceState<List<SongBookmark>?>(null, song.videoId) { value = Clips.chaptersOf(song.videoId) }
    var at by remember { mutableLongStateOf(actions.player()?.currentPosition ?: 0L) }
    PersonalSheet(title = stringResource(R.string.personal_video_chapters), subtitle = song.title, onDismiss = onDismiss) {
        val all = chapters
        if (all == null) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = coverAccent()) }
            return@PersonalSheet
        }
        val current = all.indexOfLast { it.ms <= at }
        Card {
            all.forEachIndexed { index, chapter ->
                LinkRow(
                    title = chapter.name,
                    icon = if (index == current) com.music.bitchord.ui.icons.SfIcons.Play else null,
                    value = clock(chapter.ms),
                    chevron = false,
                ) {
                    actions.player()?.takeIf { it.currentMediaItem?.mediaId == song.videoId }?.seekTo(chapter.ms)
                    at = chapter.ms
                }
            }
        }
    }
}

private val TALL = 38.dp
private const val STEP_MS = 10_000L
