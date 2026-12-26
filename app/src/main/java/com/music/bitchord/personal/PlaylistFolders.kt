package com.music.bitchord.personal

import kotlinx.serialization.Serializable

@Serializable
data class PlaylistFolder(val id: String, val name: String, val playlists: List<String> = emptyList())

/** How a playlist in a folder is drawn when the Library itself doesn't list it. */
@Serializable
data class PlaylistCard(val title: String, val subtitle: String = "", val art: String? = null)

/** The Library's folders. A playlist, held by its browse id, is in one of them at most. */
@Serializable
data class PlaylistFolders(
    val folders: List<PlaylistFolder> = emptyList(),
    val cards: Map<String, PlaylistCard> = emptyMap(),
) {
    val inside: Set<String> get() = folders.flatMapTo(HashSet()) { it.playlists }

    fun folderOf(browseId: String): PlaylistFolder? = folders.firstOrNull { browseId in it.playlists }

    fun placed(browseId: String, folderId: String?, card: PlaylistCard): PlaylistFolders =
        placed(browseId, folderId).copy(cards = if (folderId == null) cards - browseId else cards + (browseId to card))

    /** Moves [browseId] into [folderId], or out of every folder when that is null. */
    fun placed(browseId: String, folderId: String?): PlaylistFolders = copy(
        folders = folders.map { folder ->
            when {
                folder.id == folderId ->
                    if (browseId in folder.playlists) folder else folder.copy(playlists = folder.playlists + browseId)
                browseId in folder.playlists -> folder.copy(playlists = folder.playlists - browseId)
                else -> folder
            }
        },
    )

    fun created(id: String, name: String): PlaylistFolders =
        if (name.isBlank()) this else copy(folders = folders + PlaylistFolder(id, name.trim()))

    fun renamed(id: String, name: String): PlaylistFolders =
        if (name.isBlank()) this else copy(folders = folders.map { if (it.id == id) it.copy(name = name.trim()) else it })

    /** The folder goes; the playlists in it are only let out. */
    fun removed(id: String): PlaylistFolders = copy(folders = folders.filterNot { it.id == id })
}
