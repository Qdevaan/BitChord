package com.music.bitchord.personal.ui

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PlaylistSongs
import com.music.bitchord.personal.ShortcutDoes
import com.music.bitchord.personal.Shortcuts
import com.music.bitchord.personal.SmartDownloads
import com.music.bitchord.personal.SongPreview
import com.music.bitchord.personal.YouTubeSite
import com.music.bitchord.ui.navigation.AppRoute
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** What the personal build does without a page of its own: answers shortcuts, and looks after the smart downloads. */
@Composable
internal fun PersonalRequests(actions: PersonalActions) {
    val context = LocalContext.current
    val now by rememberUpdatedState(actions)
    val request by Shortcuts.pending.collectAsStateWithLifecycle()
    val player = actions.player()
    val nothing = stringResource(R.string.personal_nothing_there)

    val site by YouTubeSite.open.collectAsStateWithLifecycle()

    LaunchedEffect(player) { SongPreview.main = player }
    LaunchedEffect(site != null) { if (site != null) now.hidePlayer() }
    LaunchedEffect(request, player) {
        val asked = request ?: return@LaunchedEffect
        when (asked.does) {
            ShortcutDoes.SEARCH -> now.search("")
            ShortcutDoes.VIDEOS -> now.searchVideos(asked.id)
            ShortcutDoes.SITE -> YouTubeSite.open(asked.id, player)
            ShortcutDoes.PAGE -> PersonalPage.entries.firstOrNull { it.name == asked.id.substringBefore(':') }?.let {
                now.open(AppRoute.Personal(it, asked.id.substringAfter(':', "").ifEmpty { null }))
            }
            ShortcutDoes.OPEN -> now.openList(asked.id, asked.title)
            ShortcutDoes.PLAY, ShortcutDoes.SHUFFLE -> {
                // Left standing until there is something to play it on.
                if (player == null) return@LaunchedEffect
                val songs = PlaylistSongs.load(asked.id).getOrNull().orEmpty()
                if (songs.isEmpty()) {
                    Toast.makeText(context, nothing, Toast.LENGTH_SHORT).show()
                } else {
                    now.play(if (asked.does == ShortcutDoes.SHUFFLE) Personal.shuffled(songs) { it } else songs, 0, asked.title)
                }
            }
        }
        Shortcuts.pending.value = null
    }
    LaunchedEffect(Unit) {
        // Well after opening, when nobody is waiting for anything.
        delay(45_000)
        Shortcuts.publish(context)
        AppSettings.meteredConnection.first { it == false }
        SmartDownloads.run(context)
    }
}
