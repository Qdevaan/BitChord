package com.music.bitchord.personal

import kotlin.random.Random
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.pow

/** What the rest of the app asks of the personal build's records. */
object Personal {
    /** Until it is switched off or the app is closed, nothing played is remembered or reported. */
    val privateSession = MutableStateFlow(false)

    private class Held(val book: SongBook, val hideExplicit: Boolean, val at: Long, val gate: SongGate)

    @Volatile
    private var held: Held? = null

    val book: SongBook get() = PersonalStores.songBook.value
    val prefs: PersonalPrefs get() = PersonalStores.prefs.value

    /** Which songs may be queued right now. Made anew when the book changes, and as snoozes run out. */
    fun gate(): SongGate {
        val book = book
        val hide = prefs.hideExplicit
        val now = System.currentTimeMillis()
        held?.takeIf { it.book === book && it.hideExplicit == hide && now - it.at in 0..GATE_AGE_MS }?.let { return it.gate }
        return SongGate(book, now, hide).also { held = Held(book, hide, now, it) }
    }

    fun note(id: String?): SongNote? = id?.let { book.notes[it] }

    fun edit(song: Song, change: (SongNote) -> SongNote) =
        PersonalStores.songBook.update { it.edited(song, System.currentTimeMillis(), change) }

    fun editPrefs(change: (PersonalPrefs) -> PersonalPrefs) = PersonalStores.prefs.update(change)

    /** [items] in shuffled order: fairly dealt if that is on, by pure chance if not. */
    fun <T> shuffled(items: List<T>, random: Random = Random.Default, songOf: (T) -> Song): List<T> {
        if (!prefs.smartShuffle) return items.shuffled(random)
        val recent = ListeningStats.heardSince(System.currentTimeMillis() - RECENT_MS)
        return SmartShuffle.order(items, { leadArtistKey(songOf(it).artist) }, { songOf(it).videoId in recent }, random)
    }

    /** Whether playing [song] may go into the listening history, here and on any service. */
    fun leavesTrace(song: Song?): Boolean =
        !privateSession.value && !Clips.has(song?.videoId) && note(song?.videoId)?.untaught != true

    /** The listener's speed for a track: the player's, times the song's own. */
    fun speedFor(id: String?): Float =
        (AppSettings.playbackSpeed.value * (note(id)?.speed ?: 1f)).coerceIn(MIN_SPEED, MAX_SPEED)

    /** Linear volume of a track's own trim. */
    fun gainFor(id: String?): Float {
        val db = note(id)?.gainDb ?: 0f
        return if (db == 0f) 1f else 10f.pow(db / 20f)
    }

    const val MAX_GAIN_DB = 9f
    private const val MIN_SPEED = 0.25f
    private const val MAX_SPEED = 4f
    private const val GATE_AGE_MS = 60_000L
    private const val RECENT_MS = 36 * 3_600_000L
}
