package com.music.bitchord.personal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.download.Downloads
import com.music.bitchord.personal.AllSongs
import com.music.bitchord.personal.Personal
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.personal.SongPlace
import com.music.bitchord.personal.SongSort
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.coverAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every song in one list, wherever in the Library it sits: found by words, narrowed by place, in any order. */
@Composable
internal fun SongsPage(actions: PersonalActions, contentPadding: PaddingValues) {
    val context = LocalContext.current
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    val book by PersonalStores.songBook.state.collectAsStateWithLifecycle()
    val all by produceState<AllSongs?>(null, saved, book) {
        val device = LinkedHashMap<SongPlace, List<com.music.bitchord.data.model.Song>>()
        device[SongPlace.DOWNLOADED] = Downloads.getDownloadedSongs(context)
        if (LocalMediaRepository.hasStoragePermission(context)) device[SongPlace.DEVICE] = LocalMediaRepository.getLocalMusic(context)
        val own = OfflinePlaylists.playlists.value
        val likedHere = own.filter { OfflinePlaylists.isLikedPage(it.browseId) }.flatMap { it.songs }
        device[SongPlace.LIKED] = likedHere
        device[SongPlace.PLAYLISTS] = own.filterNot { OfflinePlaylists.isLikedPage(it.browseId) }.flatMap { it.songs } +
            LocalPlaylistStore.playlists.value.flatMap { it.songs }
        val history = ListeningStats.songHistory()
        value = withContext(Dispatchers.Default) { AllSongs(device, history, book) }
        // The account's likes come over the network, so they join when they are here.
        YtMusicRepository.allSongs(LIKED).getOrNull()?.let { liked ->
            value = withContext(Dispatchers.Default) { AllSongs(device + (SongPlace.LIKED to likedHere + liked), history, book) }
        }
    }
    var place by rememberSaveable { mutableStateOf<SongPlace?>(null) }
    var sort by rememberSaveable { mutableStateOf(SongSort.LAST_PLAYED) }
    var words by rememberSaveable { mutableStateOf("") }
    val shown = remember(all, place, sort, words) { all?.pick(place, words, sort).orEmpty() }
    val title = stringResource(R.string.personal_all_songs)

    PersonalList(contentPadding) {
        item(key = "find") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(words, stringResource(R.string.personal_songs_find)) { words = it }
                Pills(
                    options = listOf<SongPlace?>(null) + all?.places.orEmpty(),
                    label = { stringResource(it?.label ?: R.string.personal_songs_all) },
                    selected = { it == place },
                ) { place = it }
                Card(stringResource(R.string.personal_songs_sort)) {
                    // One tap for the next order: five more pills would push the songs off the screen.
                    LinkRow(stringResource(sort.label), icon = SfIcons.FilterAlt, value = count(shown.size)) {
                        sort = SongSort.entries[(sort.ordinal + 1) % SongSort.entries.size]
                    }
                }
            }
        }
        if (all == null) {
            item(key = "wait") { CircularProgressIndicator(color = coverAccent()) }
            return@PersonalList
        }
        if (shown.isEmpty()) {
            item(key = "none") { Note(stringResource(R.string.personal_nothing_there)) }
            return@PersonalList
        }
        item(key = "play") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(stringResource(R.string.play), Modifier.weight(1f), SfIcons.Play) { actions.play(shown.map { it.song }, 0, title) }
                BigButton(stringResource(R.string.shuffle), Modifier.weight(1f), SfIcons.Shuffle, quiet = true) {
                    actions.play(Personal.shuffled(shown.map { it.song }) { it }, 0, title)
                }
            }
        }
        itemsIndexed(shown, key = { _, own -> own.song.videoId }) { index, own ->
            ArtRow(
                own.song.thumbnailUrl,
                own.song.title,
                own.song.artist,
                badge = if (own.rating > 0) "★ ${own.rating}" else null,
                onLongClick = { actions.songMenu(own.song) },
            ) { actions.play(shown.map { it.song }, index, title) }
        }
    }
}

private val SongPlace.label: Int
    get() = when (this) {
        SongPlace.DOWNLOADED -> R.string.downloads
        SongPlace.DEVICE -> R.string.personal_place_device
        SongPlace.LIKED -> R.string.personal_liked
        SongPlace.PLAYLISTS -> R.string.personal_place_playlists
        SongPlace.RATED -> R.string.personal_place_rated
        SongPlace.PLAYED -> R.string.personal_place_played
    }

private val SongSort.label: Int
    get() = when (this) {
        SongSort.TITLE -> R.string.personal_sort_title
        SongSort.ARTIST -> R.string.personal_sort_artist
        SongSort.MOST_PLAYED -> R.string.personal_sort_plays
        SongSort.LAST_PLAYED -> R.string.personal_sort_last
        SongSort.RATING -> R.string.personal_sort_rating
    }

/** The account's Liked Music. */
private const val LIKED = "VLLM"
