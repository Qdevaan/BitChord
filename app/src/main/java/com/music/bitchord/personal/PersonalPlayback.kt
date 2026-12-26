package com.music.bitchord.personal

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.playback.SleepTimer
import com.music.bitchord.playback.toSong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.pow

/**
 * The playback service's hand in the personal features: a song's own speed,
 * start and end, the pitch, and stepping over what may not be played.
 *
 * Runs on the main thread, and costs nothing while nothing is set: a song's end
 * is a message the player sends itself, not a clock being watched.
 */
@OptIn(UnstableApi::class)
class PersonalPlayback(
    private val scope: CoroutineScope,
    private val session: () -> ExoPlayer?,
    private val eachPlayer: ((ExoPlayer) -> Unit) -> Unit,
    /** True while a crossfade has the players in hand, when their speed is its business. */
    private val transitioning: () -> Boolean,
) {
    private var endMessage: PlayerMessage? = null
    private var stepped = 0
    private var clipClock: Job? = null

    fun start() {
        scope.launch {
            PersonalStores.songBook.state
                .map { book -> session()?.currentMediaItem?.mediaId?.let { book.notes[it] } }
                .distinctUntilChanged()
                .collect {
                    val player = session() ?: return@collect
                    applySpeed(player)
                    armEnd(player)
                }
        }
        scope.launch {
            PersonalStores.prefs.state.map { it.pitchSemitones }.distinctUntilChanged().collect { semitones ->
                eachPlayer { applyPitch(it, semitones) }
            }
        }
    }

    /** A new player, or one rebuilt: it starts on the pitch in force. */
    fun adopt(player: ExoPlayer) = applyPitch(player, Personal.prefs.pitchSemitones)

    /** A different song became the one playing. Returns true when it was stepped over. */
    fun onTrack(item: MediaItem?, reason: Int, alreadyAudible: Boolean): Boolean {
        val player = session() ?: return false
        if (stepOver(player, item, reason)) return true
        if (item != null && player.playWhenReady && !inParty() && !Clips.has(item.mediaId)) DjVoice.onSong(item.toSong())
        if (!alreadyAudible) {
            applySpeed(player)
            val start = BookmarkJump.take(item?.mediaId)
                ?: Personal.note(item?.mediaId)?.startMs?.takeIf { it > 0L }
                ?: Clips.resumeAt(item?.mediaId)
                ?: 0L
            // Only from the top: a queue restored half way through a song stays there.
            if (start > 0L && player.currentPosition < FROM_THE_TOP_MS && !inParty()) player.seekTo(start)
        }
        armEnd(player)
        followClip(item?.mediaId)
        return false
    }

    /** Notes now and then how far a clip has come, to go on from there another day. */
    private fun followClip(id: String?) {
        clipClock?.cancel()
        clipClock = null
        if (id == null || !Clips.has(id)) return
        clipClock = scope.launch {
            while (true) {
                delay(CLIP_CLOCK_MS)
                val player = session() ?: break
                if (player.currentMediaItem?.mediaId != id) break
                if (player.isPlaying) Clips.mark(id, player.currentPosition, player.duration)
            }
        }
    }

    /**
     * The backstop for a song that may not be played but was in the queue
     * already. Only when the queue moves on by itself: one tapped is wanted.
     */
    private fun stepOver(player: ExoPlayer, item: MediaItem?, reason: Int): Boolean {
        val unwanted = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && item != null && !inParty() &&
            stepped < MAX_STEPS && player.hasNextMediaItem() && !Personal.gate().allows(item.toSong())
        if (!unwanted) {
            stepped = 0
            return false
        }
        stepped++
        player.seekToNextMediaItem()
        return true
    }

    private fun applySpeed(player: ExoPlayer) {
        if (transitioning()) return
        val speed = Personal.speedFor(player.currentMediaItem?.mediaId)
        if (player.playbackParameters.speed != speed) player.setPlaybackSpeed(speed)
    }

    private fun applyPitch(player: ExoPlayer, semitones: Float) {
        val pitch = 2f.pow(semitones / 12f)
        val now = player.playbackParameters
        if (now.pitch != pitch) player.playbackParameters = PlaybackParameters(now.speed, pitch)
    }

    /** Has the player call [onEnd] when it gets to the song's own end, if it has one. */
    private fun armEnd(player: ExoPlayer) {
        endMessage?.cancel()
        endMessage = null
        val item = player.currentMediaItem ?: return
        val note = Personal.note(item.mediaId) ?: return
        if (note.endMs <= note.startMs || inParty()) return
        endMessage = player.createMessage { _, _ -> onEnd(player, item.mediaId) }
            .setLooper(player.applicationLooper)
            .setPosition(player.currentMediaItemIndex, note.endMs)
            // Kept, so seeking back and hearing the end again ends it again.
            .setDeleteAfterDelivery(false)
            .send()
    }

    private fun onEnd(player: ExoPlayer, id: String) {
        if (player !== session() || player.currentMediaItem?.mediaId != id || transitioning()) return
        val natural = SleepTimer.afterTrack.value || player.repeatMode == Player.REPEAT_MODE_ONE || !player.hasNextMediaItem()
        // To the very end where running out means something: a timer waiting
        // for it, the song starting over, or the queue being done.
        if (natural && player.duration > 0) player.seekTo(player.duration - 1) else player.seekToNextMediaItem()
    }

    private fun inParty() = ListenTogether.state.value.inParty

    private companion object {
        const val FROM_THE_TOP_MS = 1_500L
        const val MAX_STEPS = 25
        const val CLIP_CLOCK_MS = 10_000L
    }
}
