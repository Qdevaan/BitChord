package com.music.bitchord.personal.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.personal.PersonalStores
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.navigation.AppRoute
import com.music.bitchord.ui.screens.LibraryLink

/** What a Library row that opens a personal page has for a browse id; handled by the app, as Spotify's is. */
private const val SONGS_LINK = "app:songs"
private const val LISTS_LINK = "app:lists"
private const val FOLDER_LINK = "app:folder:"

fun personalRouteOf(browseId: String): AppRoute? = when {
    browseId == SONGS_LINK -> AppRoute.Personal(PersonalPage.SONGS)
    browseId == LISTS_LINK -> AppRoute.Personal(PersonalPage.LISTS)
    browseId.startsWith(FOLDER_LINK) -> AppRoute.Personal(PersonalPage.FOLDER, browseId.removePrefix(FOLDER_LINK))
    else -> null
}

@Composable
fun personalPageTitle(route: AppRoute.Personal): String {
    val folders by PersonalStores.folders.state.collectAsStateWithLifecycle()
    val own = when (route.page) {
        PersonalPage.FOLDER -> folders.folders.firstOrNull { it.id == route.arg }?.name
        PersonalPage.CURVE -> route.arg
        PersonalPage.CHANNEL -> videoPageNames[route.arg.orEmpty()]
        else -> null
    }
    return own ?: stringResource(route.page.title)
}

/** The smart playlists and the listener's folders, as rows of the Library. */
@Composable
fun folderLinks(): List<LibraryLink> {
    val folders by PersonalStores.folders.state.collectAsStateWithLifecycle()
    fun item(title: String, subtitle: String, id: String) =
        ShelfItem(title = title, subtitle = subtitle, thumbnailUrl = null, videoId = null, browseId = id)
    val lists = LibraryLink(
        item(stringResource(R.string.personal_lists), stringResource(R.string.personal_smart_new_subtitle), LISTS_LINK),
        SfIcons.PlaylistPlay,
    )
    val songs = LibraryLink(
        item(stringResource(R.string.personal_all_songs), stringResource(R.string.personal_all_songs_subtitle), SONGS_LINK),
        SfIcons.MusicNote,
    )
    return listOf(songs, lists) + folders.folders.map { folder ->
        LibraryLink(item(folder.name, pluralStringResource(R.plurals.personal_playlists, folder.playlists.size, folder.playlists.size), FOLDER_LINK + folder.id), SfIcons.Folder)
    }
}

/** The account's playlists as the Library lists them. */
fun libraryPlaylistItems(state: UiState<LibraryPage>): List<ShelfItem> =
    (state as? UiState.Success)?.data?.shelves?.firstOrNull { it.title == YtMusicRepository.PLAYLISTS_SHELF }?.items.orEmpty()

/** The Library with the playlists that are in a folder taken off its shelf. */
@Composable
fun withoutFoldered(state: UiState<LibraryPage>): UiState<LibraryPage> {
    val folders by PersonalStores.folders.state.collectAsStateWithLifecycle()
    val inside = folders.inside
    if (inside.isEmpty() || state !is UiState.Success) return state
    return UiState.Success(
        state.data.copy(
            shelves = state.data.shelves.map { shelf ->
                if (shelf.title != YtMusicRepository.PLAYLISTS_SHELF) return@map shelf
                shelf.copy(items = shelf.items.filterNot { it.browseId in inside })
            },
        ),
    )
}

@Composable
fun withoutFoldered(items: List<ShelfItem>): List<ShelfItem> {
    val folders by PersonalStores.folders.state.collectAsStateWithLifecycle()
    val inside = folders.inside
    return if (inside.isEmpty()) items else items.filterNot { it.browseId in inside }
}
