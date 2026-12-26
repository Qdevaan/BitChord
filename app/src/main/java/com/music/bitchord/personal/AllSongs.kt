package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import java.util.Locale

enum class SongPlace { DOWNLOADED, DEVICE, LIKED, PLAYLISTS, RATED, PLAYED }

enum class SongSort { TITLE, ARTIST, MOST_PLAYED, LAST_PLAYED, RATING }

/** One song of the Library, with every place it is found in. */
class OwnSong(val song: Song, val places: Set<SongPlace>, val plays: Int, val lastPlayed: Long, val rating: Int)

/** Every song the listener has anything to do with, once each, whichever part of the Library it sits in. */
class AllSongs(sources: Map<SongPlace, List<Song>>, history: List<PlayedSong>, book: SongBook) {
    val songs: List<OwnSong>

    init {
        val played = history.associateBy { it.song.videoId }
        val found = LinkedHashMap<String, Song>()
        val places = HashMap<String, MutableSet<SongPlace>>()
        fun add(song: Song, place: SongPlace) {
            if (song.videoId.isBlank() || song.title.isBlank()) return
            // A copy on the phone stands for the song before one that has to be fetched.
            val held = found[song.videoId]
            if (held == null || (held.localUri == null && song.localUri != null)) found[song.videoId] = song
            places.getOrPut(song.videoId) { HashSet() } += place
        }
        sources.forEach { (place, songs) -> songs.forEach { add(it, place) } }
        history.filter { it.plays >= MIN_PLAYS }.forEach { add(it.song, SongPlace.PLAYED) }
        book.notes.values.filter { it.rating > 0 }.forEach { add(it.toSong(), SongPlace.RATED) }
        songs = found.map { (id, song) ->
            OwnSong(song, places.getValue(id), played[id]?.plays ?: 0, played[id]?.lastPlayed ?: 0L, book.notes[id]?.rating ?: 0)
        }
    }

    val places: List<SongPlace> = SongPlace.entries.filter { place -> songs.any { place in it.places } }

    /** Those in [place], or all, that hold every word of [words], in the order of [sort]. */
    fun pick(place: SongPlace?, words: String, sort: SongSort): List<OwnSong> {
        val wanted = words.lowercase(Locale.ROOT).split(' ').filter { it.isNotBlank() }
        val shown = songs.filter { own ->
            (place == null || place in own.places) && (
                wanted.isEmpty() || "${own.song.title} ${own.song.artist} ${own.song.albumName.orEmpty()}".lowercase(Locale.ROOT)
                    .let { text -> wanted.all { it in text } }
                )
        }
        val title = compareBy<OwnSong> { it.song.title.sortKey() }
        return shown.sortedWith(
            when (sort) {
                SongSort.TITLE -> title
                SongSort.ARTIST -> compareBy<OwnSong> { it.song.artist.sortKey() }.then(title)
                SongSort.MOST_PLAYED -> compareByDescending<OwnSong> { it.plays }.then(title)
                SongSort.LAST_PLAYED -> compareByDescending<OwnSong> { it.lastPlayed }.then(title)
                SongSort.RATING -> compareByDescending<OwnSong> { it.rating }.then(title)
            },
        )
    }

    private fun String.sortKey() = trimStart { !it.isLetterOrDigit() }.lowercase(Locale.ROOT)

    private companion object {
        /** Heard once is not yet the listener's own. */
        const val MIN_PLAYS = 2
    }
}
