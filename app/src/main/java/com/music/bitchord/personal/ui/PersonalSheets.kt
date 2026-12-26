package com.music.bitchord.personal.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import com.music.bitchord.data.model.Song
import com.music.bitchord.personal.PlaylistCard
import com.music.bitchord.personal.SmartRule
import com.music.bitchord.ui.navigation.AppRoute
import kotlinx.coroutines.MainScope

/** A sheet of the personal build, by what it is about. */
sealed interface PersonalSheetKind {
    data class AboutSong(val song: Song) : PersonalSheetKind
    /** A playlist or album; [canEdit] where its songs can be taken out. */
    data class AboutList(val browseId: String, val card: PlaylistCard, val isPlaylist: Boolean, val canEdit: Boolean) : PersonalSheetKind
    data class Credits(val song: Song) : PersonalSheetKind
    data class Chapters(val song: Song) : PersonalSheetKind
    data class Folder(val browseId: String, val card: PlaylistCard) : PersonalSheetKind
    data class Duplicates(val browseId: String, val title: String) : PersonalSheetKind
    data class Rule(val rule: SmartRule?) : PersonalSheetKind
}

/**
 * Which sheet is up. An object, so a menu row anywhere can raise one without
 * the pages between it and the host having to pass anything along.
 */
object PersonalSheets {
    var current by mutableStateOf<PersonalSheetKind?>(null)
        private set

    /** For what a sheet starts and does not wait for. */
    internal val scope = MainScope()

    fun open(sheet: PersonalSheetKind) {
        current = sheet
    }

    fun close() {
        current = null
    }
}

/** What the personal pages ask of the app around them. */
class PersonalActions(
    val player: () -> Player?,
    /** Plays a list from one of its songs, under a name for "Playing from". */
    val play: (songs: List<Song>, index: Int, from: String) -> Unit,
    /** Plays videos from the first one, with the player up unless they are only to be heard. */
    val watch: (songs: List<Song>, from: String) -> Unit,
    val openList: (browseId: String, title: String) -> Unit,
    val openAlbum: (browseId: String, title: String, artist: String, art: String?) -> Unit,
    val open: (AppRoute) -> Unit,
    /** Takes the player down to its small self. */
    val hidePlayer: () -> Unit,
    val songMenu: (Song) -> Unit,
    /** Opens search, on these words if there are any. */
    val search: (words: String) -> Unit,
    /** The same, in all of YouTube rather than its music. */
    val searchVideos: (words: String) -> Unit,
    val playNext: (List<Song>) -> Unit,
    val queue: (List<Song>) -> Unit,
    /** Asks which playlists, as many as wanted. */
    val addToPlaylists: (List<Song>) -> Unit,
    val download: (List<Song>) -> Unit,
    /** The songs of an open list changed on disk or on the account. */
    val reloadList: (browseId: String) -> Unit,
)

/** Draws the open sheet. Placed once, over everything. */
@Composable
fun PersonalSheetHost(actions: PersonalActions) {
    when (val sheet = PersonalSheets.current) {
        is PersonalSheetKind.AboutSong -> SongSheet(sheet.song, actions, PersonalSheets::close)
        is PersonalSheetKind.AboutList -> ListSheet(sheet, actions, PersonalSheets::close)
        is PersonalSheetKind.Credits -> CreditsSheet(sheet.song, actions, PersonalSheets::close)
        is PersonalSheetKind.Chapters -> ChaptersSheet(sheet.song, actions, PersonalSheets::close)
        is PersonalSheetKind.Folder -> FolderSheet(sheet.browseId, sheet.card, PersonalSheets::close)
        is PersonalSheetKind.Duplicates -> DuplicatesSheet(sheet.browseId, sheet.title, actions, PersonalSheets::close)
        is PersonalSheetKind.Rule -> RuleSheet(sheet.rule, actions, PersonalSheets::close)
        null -> Unit
    }
}
