package com.music.bitchord.personal.ui

import com.music.bitchord.data.model.ShelfItem
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.personal.NewReleases
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.SmartList
import com.music.bitchord.personal.SmartPages
import com.music.bitchord.personal.SmartPlaylists
import com.music.bitchord.personal.SmartRule
import com.music.bitchord.personal.songsOf
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.coverAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private class FilledList(val browseId: String, val title: String, val songs: List<Song>, val rule: SmartRule? = null)

/** The self-filling playlists: the ones that are always there, the listener's own, and one for every tag. */
@Composable
internal fun ListsPage(actions: PersonalActions, contentPadding: PaddingValues) {
    val book by PersonalStores.songBook.state.collectAsStateWithLifecycle()
    val rules by PersonalStores.smart.state.collectAsStateWithLifecycle()
    val titles = SmartList.entries.associateWith { stringResource(SmartPages.title(it)) }
    val lists by produceState<List<FilledList>?>(null, book, rules) {
        value = withContext(Dispatchers.Default) {
            val filled = SmartPages.filled()
            SmartList.entries.map { FilledList(SmartPlaylists.browseId(it), titles.getValue(it), filled.songs(it)) } +
                rules.rules.map { FilledList(SmartPlaylists.browseId(it), it.name, filled.songs(it), it) } +
                book.tags.map { tag ->
                    val id = SmartPlaylists.tagBrowseId(tag)
                    FilledList(id, tag, filled.songsOf(id, rules).orEmpty())
                }
        }
    }
    val fixed = SmartList.entries.size
    PersonalList(contentPadding) {
        val all = lists
        if (all == null) {
            item { CircularProgressIndicator(color = coverAccent()) }
            return@PersonalList
        }
        item(key = "fixed") {
            Card {
                SmartList.entries.forEachIndexed { index, list ->
                    val entry = all[index]
                    ArtRow(
                        art = entry.songs.firstOrNull()?.thumbnailUrl,
                        title = entry.title,
                        subtitle = if (entry.songs.isEmpty()) stringResource(SmartPages.subtitle(list)) else count(entry.songs.size),
                    ) { actions.openList(entry.browseId, entry.title) }
                }
            }
        }
        item(key = "own") {
            Card(stringResource(R.string.personal_smart_own)) {
                all.drop(fixed).filter { it.rule != null }.forEach { entry ->
                    ArtRow(
                        art = entry.songs.firstOrNull()?.thumbnailUrl,
                        title = entry.title,
                        subtitle = count(entry.songs.size),
                        onLongClick = { PersonalSheets.open(PersonalSheetKind.Rule(entry.rule)) },
                    ) { actions.openList(entry.browseId, entry.title) }
                }
                LinkRow(
                    title = stringResource(R.string.personal_smart_new),
                    subtitle = stringResource(R.string.personal_smart_hold),
                    icon = SfIcons.Add,
                    chevron = false,
                ) { PersonalSheets.open(PersonalSheetKind.Rule(null)) }
            }
        }
        val tags = all.drop(fixed).filter { it.rule == null }
        if (tags.isNotEmpty()) {
            item(key = "tags") {
                Card(stringResource(R.string.personal_tags)) {
                    tags.forEach { entry ->
                        ArtRow(
                            art = entry.songs.firstOrNull()?.thumbnailUrl,
                            title = entry.title,
                            subtitle = count(entry.songs.size),
                        ) { actions.openList(entry.browseId, entry.title) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun count(songs: Int): String = pluralStringResource(R.plurals.personal_songs, songs, songs)

/** One of the Library's folders: what is in it, and its own name and end. */
@Composable
internal fun FolderPage(folderId: String, playlists: LibraryPlaylists, onBack: () -> Unit, contentPadding: PaddingValues) {
    val state by PersonalStores.folders.state.collectAsStateWithLifecycle()
    val folder = state.folders.firstOrNull { it.id == folderId } ?: return
    val byId = remember(playlists.items) { playlists.items.associateBy { it.browseId } }
    val inside = folder.playlists.mapNotNull { id ->
        byId[id] ?: state.cards[id]?.let { ShelfItem(it.title, it.subtitle, it.art, videoId = null, browseId = id) }
    }
    var name by remember(folderId) { mutableStateOf(folder.name) }
    PersonalList(contentPadding) {
        item(key = "inside") {
            if (inside.isEmpty()) {
                Note(stringResource(R.string.personal_folder_empty))
            } else {
                Card {
                    inside.forEach { item ->
                        ArtRow(
                            art = item.thumbnailUrl,
                            title = item.title,
                            subtitle = item.subtitle,
                            onLongClick = { playlists.menu(item) },
                        ) { playlists.open(item) }
                    }
                }
            }
        }
        item(key = "name") {
            Field(name, stringResource(R.string.personal_name)) { typed ->
                name = typed
                PersonalStores.folders.update { it.renamed(folderId, typed) }
            }
        }
        item(key = "remove") {
            Card {
                LinkRow(
                    title = stringResource(R.string.personal_folder_delete),
                    subtitle = stringResource(R.string.personal_folder_delete_subtitle),
                    icon = SfIcons.Trash,
                    chevron = false,
                    danger = true,
                ) {
                    PersonalStores.folders.update { it.removed(folderId) }
                    onBack()
                }
            }
        }
    }
}

/** What the artists played most have put out lately. */
@Composable
internal fun ReleasesPage(actions: PersonalActions, contentPadding: PaddingValues) {
    val shelf by PersonalStores.releases.state.collectAsStateWithLifecycle()
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun look(force: Boolean) {
        loading = true
        scope.launch {
            failed = !NewReleases.refresh(force)
            loading = false
        }
    }
    LaunchedEffect(Unit) { look(force = false) }
    val now = remember { System.currentTimeMillis() }
    val fresh = remember(shelf) { shelf.fresh(LocalDate.now().year, now) }
    PersonalList(contentPadding) {
        if (loading) {
            item(key = "loading") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                    CircularProgressIndicator(color = coverAccent())
                    Note(stringResource(R.string.personal_releases_looking), Modifier.padding(start = 12.dp, top = 8.dp))
                }
            }
        } else if (fresh.isEmpty()) {
            item(key = "none") {
                Note(stringResource(if (failed) R.string.personal_releases_failed else R.string.personal_releases_none))
            }
        }
        if (fresh.isNotEmpty()) {
            item(key = "fresh") {
                Card {
                    fresh.forEach { release ->
                        ArtRow(
                            art = release.art,
                            title = release.title,
                            subtitle = listOfNotNull(release.artist, release.year.takeIf { it > 0 }?.toString()).joinToString(" · "),
                            badge = if (release.seen > 0L) stringResource(R.string.personal_new) else null,
                        ) { actions.openAlbum(release.browseId, release.title, release.artist, release.art) }
                    }
                }
            }
        }
        if (!loading) {
            item(key = "again") {
                BigButton(stringResource(R.string.personal_look_again), Modifier.fillMaxWidth(), quiet = true) { look(force = true) }
            }
        }
    }
}
