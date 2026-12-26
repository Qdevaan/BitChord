package com.music.bitchord.personal.ui

import android.app.SearchManager
import android.content.Intent
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.personal.PlaylistSongs
import com.music.bitchord.personal.SmartList
import com.music.bitchord.personal.SmartPages
import com.music.bitchord.personal.SmartPlaylists
import com.music.bitchord.playback.MusicLink
import com.music.bitchord.playback.toSong
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.coverAccent
import com.music.bitchord.ui.theme.onAccent
import kotlinx.coroutines.launch

/** What the player has on, as far as a page of big buttons cares. */
internal data class NowOn(val song: Song? = null, val playing: Boolean = false)

/** Follows [player] for as long as the page is up. */
@Composable
internal fun rememberNowOn(player: Player?): State<NowOn> {
    fun Player.now() = NowOn(currentMediaItem?.toSong(), isPlaying || (playWhenReady && playbackState == Player.STATE_BUFFERING))
    val state = remember(player) { mutableStateOf(player?.now() ?: NowOn()) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                state.value = player.now()
            }
        }
        player?.addListener(listener)
        onDispose { player?.removeListener(listener) }
    }
    return state
}

/** For the car: a few things, each big enough to hit without looking for it. The screen stays on. */
@Composable
internal fun DrivePage(actions: PersonalActions, contentPadding: PaddingValues) {
    val view = LocalView.current
    DisposableEffect(view) {
        val before = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = before }
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = actions.player()
    val now by rememberNowOn(player)
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val said = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        // The same road "Hey Google, play ..." comes in by.
        if (!said.isNullOrBlank()) {
            MusicLink.consume(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(SearchManager.QUERY, said))
        }
    }
    val prompt = stringResource(R.string.personal_drive_say)
    val noVoice = stringResource(R.string.personal_drive_no_voice)
    val nothing = stringResource(R.string.personal_nothing_there)

    fun start(id: String, title: String) {
        scope.launch {
            val songs = PlaylistSongs.load(id).getOrNull().orEmpty()
            if (songs.isEmpty()) {
                Toast.makeText(context, nothing, Toast.LENGTH_SHORT).show()
            } else {
                actions.play(songs.shuffled(), 0, title)
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Text(
                now.song?.title ?: stringResource(R.string.personal_drive_silent),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                now.song?.artist.orEmpty(),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Block(
            icon = if (now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            label = stringResource(if (now.playing) R.string.pause else R.string.play),
            modifier = Modifier.fillMaxWidth().height(150.dp),
            strong = true,
            iconSize = 84,
        ) {
            when {
                player == null -> Unit
                now.playing -> player.pause()
                else -> {
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    player.play()
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Block(Icons.Rounded.SkipPrevious, stringResource(R.string.personal_drive_back), Modifier.weight(1f).height(120.dp), iconSize = 60) {
                player?.seekToPrevious()
            }
            Block(Icons.Rounded.SkipNext, stringResource(R.string.personal_drive_next), Modifier.weight(1f).height(120.dp), iconSize = 60) {
                player?.seekToNext()
            }
        }
        Block(SfIcons.MusicMicrophone, stringResource(R.string.personal_drive_ask), Modifier.fillMaxWidth().height(96.dp), named = true) {
            val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            // A phone may have nothing that listens.
            runCatching { listen.launch(ask) }.onFailure { Toast.makeText(context, noVoice, Toast.LENGTH_SHORT).show() }
        }
        val forNow = stringResource(R.string.personal_shortcut_now)
        val favourites = stringResource(SmartPages.title(SmartList.FAVOURITES))
        val downloads = stringResource(R.string.downloads)
        Block(SfIcons.AutoAwesome, forNow, Modifier.fillMaxWidth().height(80.dp), named = true) {
            start(SmartPlaylists.browseId(SmartList.NOW), forNow)
        }
        Block(SfIcons.HeartFill, favourites, Modifier.fillMaxWidth().height(80.dp), named = true) {
            start(SmartPlaylists.browseId(SmartList.FAVOURITES), favourites)
        }
        Block(SfIcons.Downloaded, downloads, Modifier.fillMaxWidth().height(80.dp), named = true) { start(PlaylistSongs.DOWNLOADS, downloads) }
        Note(stringResource(R.string.personal_drive_note))
    }
}

@Composable
private fun Block(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    strong: Boolean = false,
    named: Boolean = false,
    iconSize: Int = 34,
    onClick: () -> Unit,
) {
    val ink = if (strong) onAccent(coverAccent()) else MaterialTheme.colorScheme.onSurface
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(CARD)
            .background(if (strong) coverAccent() else MaterialTheme.colorScheme.surface)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon, contentDescription = label.takeUnless { named }, tint = ink, modifier = Modifier.size(iconSize.dp))
            if (named) Text(label, style = MaterialTheme.typography.titleLarge, color = ink, maxLines = 1)
        }
    }
}
