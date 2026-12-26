package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.rememberRemoteArtworkUrl
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.ui.components.NoArtwork
import com.music.bitchord.R
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.theme.coverAccent
import com.music.bitchord.ui.theme.onAccent
import java.time.LocalTime

/** One of the round-ended buttons under the "Keep listening" card. */
data class QuickAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** What Home opens with, for the hour it is opened at. */
@Composable
fun homeGreeting(): String = stringResource(
    when (LocalTime.now().hour) {
        in 5..11 -> R.string.personal_morning
        in 12..17 -> R.string.personal_afternoon
        in 18..22 -> R.string.personal_evening
        else -> R.string.personal_night
    },
)

/**
 * The head of Home: the song that was left playing, large enough to hit
 * without looking, and the places most visits are headed for.
 */
@Composable
fun KeepListening(
    song: Song?,
    next: Song?,
    isPlaying: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    actions: List<QuickAction>,
) {
    Column(Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 22.dp)) {
        if (song != null) {
            KeepListeningCard(song, next, isPlaying, position, durationMs, onOpen, onPlayPause)
            Spacer(Modifier.height(10.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            actions.chunked(ACTIONS_IN_A_ROW).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { action ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(ACTION_SHAPE)
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable(onClick = action.onClick)
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                        ) {
                            Icon(
                                action.icon,
                                contentDescription = null,
                                tint = coverAccent(),
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = action.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeepListeningCard(
    song: Song,
    next: Song?,
    isPlaying: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
) {
    val accent = coverAccent()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(CARD_SHAPE)
            .background(MaterialTheme.colorScheme.surface)
            .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.06f))))
            .clickable(onClick = onOpen)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(92.dp)
                    .clip(ART_SHAPE)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                NoArtwork()
                AsyncImage(
                    model = rememberRemoteArtworkUrl(song)?.artworkAt(CARD_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        if (isPlaying) R.string.personal_playing_now else R.string.personal_keep_listening,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                )
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .clickable(onClick = onPlayPause),
            ) {
                Icon(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play),
                    tint = onAccent(accent),
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
        // Read while drawing, so the position moving redraws this line alone.
        Box(
            Modifier
                .padding(top = 14.dp)
                .fillMaxWidth()
                .height(4.dp)
                .drawBehind {
                    val round = CornerRadius(size.height / 2)
                    drawRoundRect(track, cornerRadius = round)
                    if (durationMs > 0) {
                        val played = (position.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                        drawRoundRect(accent, size = Size(size.width * played, size.height), cornerRadius = round)
                    }
                },
        )
        if (next != null) {
            Text(
                text = stringResource(R.string.personal_up_next, next.title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

/** Discover's heading, over both of its pages: what to browse, and what was mixed for the listener. */
@Composable
fun DiscoverHeader(mixes: Boolean, onChange: (mixes: Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = PAGE_GUTTER)) {
        Text(
            text = stringResource(R.string.personal_discover),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        PillSegmentedControl(
            options = listOf(
                stringResource(R.string.personal_discover_genres),
                stringResource(R.string.personal_discover_mixes),
            ),
            selectedIndex = if (mixes) 1 else 0,
            onSelect = { onChange(it == 1) },
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
    }
}

private val CARD_SHAPE = RoundedCornerShape(28.dp)
private val ART_SHAPE = RoundedCornerShape(18.dp)
private val ACTION_SHAPE = RoundedCornerShape(20.dp)

private const val ACTIONS_IN_A_ROW = 3
