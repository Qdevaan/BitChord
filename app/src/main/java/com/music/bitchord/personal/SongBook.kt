package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import kotlinx.serialization.Serializable
import java.util.Locale

/** A marked place in a long track. */
@Serializable
data class SongBookmark(val ms: Long, val name: String = "")

/**
 * What the listener has said about one song: its stars and tags, whether it may
 * be played or learned from, and how it is to be played.
 *
 * Holds enough of the song to draw its row and play it again, since a song
 * rated once may be in no playlist at all.
 */
@Serializable
data class SongNote(
    val id: String,
    val title: String = "",
    val artist: String = "",
    val artistId: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val art: String? = null,
    val length: String? = null,
    val uri: String? = null,
    /** One to five, or 0 for none. */
    val rating: Int = 0,
    val tags: List<String> = emptyList(),
    val never: Boolean = false,
    /** Kept out of queues until this moment. */
    val snoozedUntil: Long = 0L,
    /** Playing it leaves no trace in the history suggestions are made from. */
    val untaught: Boolean = false,
    val gainDb: Float = 0f,
    val speed: Float = 1f,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val bookmarks: List<SongBookmark> = emptyList(),
    val changed: Long = 0L,
) {
    /** Nothing has been said about this song, so there is nothing to keep. */
    val isBlank: Boolean
        get() = rating == 0 && tags.isEmpty() && !never && snoozedUntil == 0L && !untaught &&
            !changesSound && bookmarks.isEmpty()

    val changesSound: Boolean
        get() = gainDb != 0f || speed != 1f || startMs > 0L || endMs > 0L

    fun toSong() = Song(
        videoId = id,
        title = title,
        artist = artist,
        thumbnailUrl = art,
        durationText = length,
        artistId = artistId,
        albumId = albumId,
        albumName = album,
        localUri = uri,
    )

    companion object {
        fun of(song: Song) = SongNote(
            id = song.videoId,
            title = song.title,
            artist = song.artist,
            artistId = song.artistId,
            album = song.albumName,
            albumId = song.albumId,
            art = song.thumbnailUrl,
            length = song.durationText,
            uri = song.localUri,
        )
    }
}

@Serializable
data class SongBook(
    val notes: Map<String, SongNote> = emptyMap(),
    /** Artists never to play, by [artistKey], with the name as it is written. */
    val blockedArtists: Map<String, String> = emptyMap(),
) {
    val tags: List<String>
        get() = notes.values.flatMap { it.tags }.distinct().sortedBy { it.lowercase(Locale.ROOT) }

    /** This book after [change] to the note on [song], which is dropped once it says nothing. */
    fun edited(song: Song, now: Long, change: (SongNote) -> SongNote): SongBook {
        val before = notes[song.videoId] ?: SongNote.of(song)
        val after = change(before).copy(changed = now)
        return copy(notes = if (after.isBlank) notes - song.videoId else notes + (song.videoId to after))
    }

    fun withArtistBlocked(name: String, blocked: Boolean): SongBook {
        val key = artistKey(name)
        if (key.isEmpty()) return this
        return copy(blockedArtists = if (blocked) blockedArtists + (key to name.trim()) else blockedArtists - key)
    }
}

internal fun artistKey(name: String): String = name.trim().lowercase(Locale.ROOT)

/** Everyone credited on [song], by [artistKey]: the names its row links to, or its byline taken apart. */
internal fun creditedKeys(song: Song): Set<String> {
    val keys = LinkedHashSet<String>()
    song.artists.mapTo(keys) { artistKey(it.name) }
    // The byline whole as well, for a name with a separator in it.
    keys += artistKey(song.artist)
    song.artist.split(CREDIT_SEPARATORS).mapTo(keys, ::artistKey)
    keys.remove("")
    return keys
}

internal fun leadArtistKey(byline: String): String =
    byline.split(CREDIT_SEPARATORS).firstOrNull { it.isNotBlank() }?.let(::artistKey).orEmpty()

private val CREDIT_SEPARATORS =
    Regex("""\s*[,;]\s*|\s+(?:&|x|feat\.?|ft\.?|featuring|with)\s+""", RegexOption.IGNORE_CASE)

/** The same recording under another id: the video of a song, or a second upload of it. */
internal fun twinKey(title: String, artist: String): String =
    title.trim().lowercase(Locale.ROOT) + "\u0000" + artistKey(artist)

/**
 * Which songs may be put in a queue at [now].
 *
 * Asked for whole lists at a time, so the book is boiled down to sets once.
 */
class SongGate(book: SongBook, now: Long, private val hideExplicit: Boolean = false) {
    private val ids = HashSet<String>()
    private val twins = HashSet<String>()
    private val artists = book.blockedArtists.keys

    init {
        book.notes.values.forEach { note ->
            if (note.never || note.snoozedUntil > now) {
                ids += note.id
                if (note.title.isNotBlank()) twins += twinKey(note.title, note.artist)
            }
        }
    }

    val isOpen: Boolean get() = ids.isEmpty() && artists.isEmpty() && !hideExplicit

    fun allows(song: Song): Boolean {
        if (isOpen) return true
        if (hideExplicit && song.isExplicit == true) return false
        if (song.videoId in ids) return false
        if (twins.isNotEmpty() && twinKey(song.title, song.artist) in twins) return false
        return artists.isEmpty() || creditedKeys(song).none { it in artists }
    }

    fun filter(songs: List<Song>): List<Song> = if (isOpen) songs else songs.filter(::allows)
}
