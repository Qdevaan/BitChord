package com.music.bitchord.personal

import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.download.Downloads

/** Every song of a playlist or album by its browse id, wherever it is kept, for the places with no page open. */
object PlaylistSongs {
    suspend fun load(browseId: String): Result<List<Song>> = runCatching {
        val context = PersonalStores.app
        when {
            SmartPlaylists.isSmart(browseId) -> SmartPages.songs(browseId)
            OfflinePlaylists.isOfflinePlaylist(browseId) ->
                LocalMediaRepository.present(context, OfflinePlaylists.get(browseId)?.songs.orEmpty())
            browseId == DOWNLOADS -> Downloads.getDownloadedSongs(context)
            else -> LocalPlaylistStore.getPlaylist(browseId)?.songs
                ?: Downloads.recordIdOf(browseId)?.let { Downloads.getCollectionSongs(context, it) }
                ?: YtMusicRepository.allSongs(browseId).getOrThrow()
        }
    }

    const val DOWNLOADS = "local:downloads"
}
