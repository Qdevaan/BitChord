package com.music.bitchord.personal

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.playback.toMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Plays a stretch from the middle of a song without touching the queue: a
 * taste of a song held in a list, and the clips of the quiz. What was playing
 * waits, and goes on after.
 */
@OptIn(UnstableApi::class)
object SongPreview {
    /** The service's own way to a song's sound, set while the service is up. */
    @Volatile
    var sources: MediaSource.Factory? = null

    /** The app's player, which waits while a preview plays. */
    var main: Player? = null

    enum class Stage { LOADING, PLAYING, FAILED }
    data class State(val song: Song, val stage: Stage)

    private val _state = MutableStateFlow<State?>(null)
    val state = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: ExoPlayer? = null
    private var ending: Job? = null
    private var waiting: Player? = null

    /** Starts [song] about [from] of the way in, for [seconds]; [main] is the player that has to wait. */
    fun play(context: Context, song: Song, main: Player? = this.main, from: Float = 0.35f, seconds: Int = 20) {
        val again = waiting ?: main?.takeIf { it.playWhenReady }
        release()
        val factory = sources
        if (factory == null) {
            _state.value = State(song, Stage.FAILED)
            return
        }
        waiting = again?.also { it.pause() }
        _state.value = State(song, Stage.LOADING)
        val fresh = ExoPlayer.Builder(context.applicationContext, factory)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                false,
            )
            .build()
        player = fresh
        fresh.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) _state.value = State(song, Stage.PLAYING)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (player === fresh) {
                    stop()
                    _state.value = State(song, Stage.FAILED)
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED && player === fresh) stop()
            }
        })
        fresh.setMediaItem(song.toMediaItem(), (song.durationMillis() * from).toLong())
        fresh.prepare()
        fresh.play()
        ending = scope.launch {
            val giveUp = System.currentTimeMillis() + LOADING_MS
            while (!fresh.isPlaying && System.currentTimeMillis() < giveUp) delay(100)
            if (!fresh.isPlaying) {
                stop()
                _state.value = State(song, Stage.FAILED)
                return@launch
            }
            delay(seconds * 1000L)
            repeat(FADE_STEPS) {
                fresh.volume = 1f - (it + 1f) / FADE_STEPS
                delay(50)
            }
            stop()
        }
    }

    /** Ends it, and lets what was waiting go on. */
    fun stop() {
        release()
        _state.value = null
        waiting?.play()
        waiting = null
    }

    private fun release() {
        ending?.cancel()
        ending = null
        player?.release()
        player = null
    }

    private const val LOADING_MS = 15_000L
    private const val FADE_STEPS = 12
}
