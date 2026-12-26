package com.music.bitchord.personal.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PlaylistSongs
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.coverAccent
import com.music.bitchord.ui.theme.onAccent

/** Picks any number of a list's songs, and does one thing with all of them. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun SelectPage(browseId: String, actions: PersonalActions, contentPadding: PaddingValues) {
    var songs by remember(browseId) { mutableStateOf<List<Song>?>(null) }
    var failed by remember(browseId) { mutableStateOf(false) }
    var picked by remember(browseId) { mutableStateOf(emptySet<Int>()) }
    LaunchedEffect(browseId) {
        songs = PlaylistSongs.load(browseId).getOrElse {
            failed = true
            emptyList()
        }
    }
    val list = songs
    val chosen = remember(list, picked) { picked.sorted().mapNotNull { list?.getOrNull(it) } }
    fun act(action: (List<Song>) -> Unit) {
        if (chosen.isNotEmpty()) action(chosen)
    }

    PersonalList(contentPadding) {
        if (list == null) {
            item { CircularProgressIndicator(color = coverAccent()) }
            return@PersonalList
        }
        if (list.isEmpty()) {
            item { Note(stringResource(if (failed) R.string.personal_list_failed else R.string.personal_nothing_there)) }
            return@PersonalList
        }
        stickyHeader(key = "actions") {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CARD)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (chosen.isEmpty()) stringResource(R.string.personal_select_hint) else count(chosen.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    val every = chosen.size == list.size
                    Action(stringResource(if (every) R.string.personal_select_none else R.string.select_all)) {
                        picked = if (every) emptySet() else list.indices.toSet()
                    }
                }
                if (chosen.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Action(stringResource(R.string.add_to_playlist)) { act(actions.addToPlaylists) }
                        Action(stringResource(R.string.play_next)) { act(actions.playNext) }
                        Action(stringResource(R.string.add_to_queue)) { act(actions.queue) }
                        Action(stringResource(R.string.download)) { act(actions.download) }
                        Action(stringResource(R.string.personal_select_love)) {
                            act { all -> all.forEach { song -> Personal.edit(song) { it.copy(rating = 5) } } }
                        }
                        Action(stringResource(R.string.personal_never_play)) {
                            act { all -> all.forEach { song -> Personal.edit(song) { it.copy(never = true) } } }
                        }
                    }
                }
            }
        }
        itemsIndexed(list, key = { index, _ -> index }) { index, song ->
            val on = index in picked
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .semantics { selected = on }
                    .clickable(role = Role.Checkbox) { picked = if (on) picked - index else picked + index }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                AsyncImage(
                    model = song.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Icon(
                    SfIcons.Check,
                    contentDescription = null,
                    tint = if (on) onAccent(coverAccent()) else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (on) coverAccent() else MaterialTheme.colorScheme.surfaceVariant)
                        .padding(6.dp)
                        .size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun Action(text: String, onClick: () -> Unit) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurface,
    modifier = Modifier
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.background)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 10.dp),
)
