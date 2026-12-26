package com.music.bitchord.personal

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.Player
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.toSong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * The videos YouTube plays on its own page only.
 *
 * To most videos that aren't music, YouTube answers a player other than its own
 * that it should sign in and prove it is no robot. That is YouTube's call, and
 * nothing here argues with it: such a video opens on youtube.com, inside the app.
 */
object YouTubeSite {
    /** [song] on YouTube's page from [startMs] on, and what is to follow it. */
    data class Watching(val song: Song, val next: List<Song> = emptyList(), val startMs: Long = 0L)

    private val _open = MutableStateFlow<Watching?>(null)
    val open = _open.asStateFlow()

    /** Whether the page is up and its video runs. */
    val playing = MutableStateFlow(false)

    /** Whether the app is on screen, without which there is nowhere to show a page. */
    @Volatile
    var inFront = false

    private val refusals = ConcurrentHashMap<String, Int>()

    /** When YouTube last turned the app's own player away, and whether an account was asking. */
    @Volatile
    private var refused: Refusal? = null

    private class Refusal(val at: Long, val signedIn: Boolean)

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val signedIn: Boolean get() = !Innertube.cookie.isNullOrBlank()

    /** Having just been turned away for one video, there is no use in asking for the next. */
    private fun turnedAway(): Boolean =
        refused?.let { it.signedIn == signedIn && SystemClock.elapsedRealtime() - it.at < STAY_AWAY_MS } == true

    /** Opens [songs] on YouTube's page if that is where they will end up anyway. False leaves them to the app's player. */
    fun watch(songs: List<Song>, player: Player?): Boolean {
        val first = songs.firstOrNull() ?: return false
        if (!inFront || inParty() || !turnedAway() || !Clips.has(first.videoId)) return false
        player?.pause()
        show(songs)
        return true
    }

    /**
     * One of YouTube's answers to the app's player was a refusal of [videoId].
     * Signed out, two of them settle it, or one with nothing better soon after. With an account the ones that count
     * come last, so there the player is let to try them all: see [takeOver].
     */
    fun onRefused(videoId: String) {
        if (signedIn || !Clips.has(videoId)) return
        when (refusals.merge(videoId, 1) { before, one -> before + one }) {
            1 -> main.postDelayed({ giveUp(videoId) }, PATIENCE_MS)
            REFUSALS -> main.post { giveUp(videoId) }
        }
    }

    private fun giveUp(videoId: String) {
        val player = SongPreview.main ?: return
        if (player.currentMediaItem?.mediaId == videoId && player.playbackState == Player.STATE_BUFFERING && player.playWhenReady) takeOver(player)
    }

    /** Opens YouTube's page of a video, whether or not the app could play it. */
    fun open(videoId: String, player: Player?) {
        if (!ID.matches(videoId)) return
        player?.pause()
        show(listOf(Song(videoId = videoId, title = "YouTube", artist = "", thumbnailUrl = null)))
    }

    /** Has YouTube's page play what [player] could not. False where that is no way out. */
    fun takeOver(player: Player): Boolean {
        val song = player.currentMediaItem?.toSong() ?: return false
        val clip = Clips.has(song.videoId)
        if (!inFront || inParty() || !(clip || song.isVideo) || !ID.matches(song.videoId)) return false
        if (clip) refused = Refusal(SystemClock.elapsedRealtime(), signedIn)
        val index = player.currentMediaItemIndex
        val last = minOf(player.mediaItemCount, index + 1 + MOST_NEXT)
        val rest = (index + 1 until last).map { player.getMediaItemAt(it).toSong() }.takeWhile { Clips.has(it.videoId) }
        player.pause()
        player.stop()
        show(listOf(song) + rest)
        return true
    }

    /** The video ran out. */
    fun next() {
        val now = _open.value ?: return
        if (now.next.isNotEmpty()) show(now.next)
    }

    fun close() {
        _open.value = null
        playing.value = false
    }

    private fun show(songs: List<Song>) {
        val song = songs.first()
        refusals.remove(song.videoId)
        _open.value = Watching(song, songs.drop(1), Clips.resumeAt(song.videoId) ?: 0L)
    }

    private fun inParty() = ListenTogether.state.value.inParty

    /** YouTube's page of [videoId], from [startMs] on. */
    internal fun address(videoId: String, startMs: Long): String =
        "https://m.youtube.com/watch?v=$videoId" + if (startMs >= 1_000L) "&t=${startMs / 1_000L}s" else ""

    private val ID = Regex("[A-Za-z0-9_-]{11}")
    private const val REFUSALS = 2
    private const val PATIENCE_MS = 4_000L
    private const val MOST_NEXT = 50
    private const val STAY_AWAY_MS = 60 * 60_000L
}

/** What YouTube's page says of its video: how far it is, and where on the page, in the page's own points. */
data class SiteLook(
    val videoId: String?,
    val ms: Long,
    val length: Long,
    val playing: Boolean,
    val ended: Boolean,
    /** An advertisement, whose place is not the video's. */
    val ad: Boolean,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    companion object {
        /** Asks the page. Only looks: nothing on it is changed. */
        const val QUESTION = "(function(){var v=document.querySelector('video');if(!v)return '';var r=v.getBoundingClientRect();" +
            "return [new URLSearchParams(location.search).get('v')||'',Math.round(v.currentTime*1000),Math.round((isFinite(v.duration)?v.duration:0)*1000)," +
            "v.paused?0:1,v.ended?1:0,document.querySelector('.ad-showing')?1:0,r.left,r.top,r.width,r.height].join(',')})()"

        /** Reads the answer, or null when the page has no video. */
        fun of(answer: String?): SiteLook? {
            val parts = answer.orEmpty().trim('"').split(',')
            if (parts.size != 10) return null
            val numbers = parts.drop(1).map { it.toDoubleOrNull()?.takeIf(Double::isFinite) ?: return null }
            return SiteLook(
                videoId = parts[0].ifEmpty { null },
                ms = numbers[0].toLong(),
                length = numbers[1].toLong().coerceAtLeast(0L),
                playing = numbers[2] == 1.0,
                ended = numbers[3] == 1.0,
                ad = numbers[4] == 1.0,
                left = numbers[5].toFloat(),
                top = numbers[6].toFloat(),
                width = numbers[7].toFloat(),
                height = numbers[8].toFloat(),
            )
        }
    }
}
