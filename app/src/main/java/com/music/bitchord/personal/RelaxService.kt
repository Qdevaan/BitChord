package com.music.bitchord.personal

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.music.bitchord.MainActivity
import com.music.bitchord.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.thread

/** The sleep and focus sounds as they stand: what is on, how loud, and until when. */
object Relax {
    private val _playing = MutableStateFlow(false)
    val playing = _playing.asStateFlow()

    /** When it fades out, on the phone's running clock, or null to go on until stopped. */
    val endsAt = MutableStateFlow<Long?>(null)

    fun start(context: Context, minutes: Int) {
        endsAt.value = if (minutes > 0) SystemClock.elapsedRealtime() + minutes * 60_000L else null
        if (_playing.value) return
        runCatching { ContextCompat.startForegroundService(context, Intent(context, RelaxService::class.java)) }
            .onSuccess { _playing.value = true }
            .onFailure { Log.w("BitChordRelax", "Could not start", it) }
    }

    fun stop() {
        _playing.value = false
    }

    internal fun ended() {
        _playing.value = false
        endsAt.value = null
    }
}

/**
 * Plays the sleep and focus sounds. Takes no audio focus on purpose: they are
 * as much for under the music as for on their own.
 */
class RelaxService : Service() {
    @Volatile
    private var ending = false
    private var worker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        showNotification()
        if (intent?.action == ACTION_STOP) Relax.stop()
        if (worker == null) worker = thread(name = "relax", priority = Thread.MAX_PRIORITY) { play() }
        return START_NOT_STICKY
    }

    private fun play() {
        val awake = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bitchord:relax")
        awake?.acquire(LONGEST_MS)
        var track: AudioTrack? = null
        try {
            val format = AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
            val least = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                )
                .setAudioFormat(format)
                // Half a second ahead, so the processor can rest between helpings.
                .setBufferSizeInBytes(maxOf(least, RATE * 2 * 4 / 2))
                .build()
            val mixer = RelaxMixer(RATE, System.nanoTime())
            val chunk = FloatArray(RATE / 5 * 2)
            track.play()
            while (!ending) {
                val over = Relax.endsAt.value?.let { SystemClock.elapsedRealtime() >= it } == true
                mixer.masterWanted = if (over || !Relax.playing.value) 0f else 1f
                Personal.prefs.relax.let { levels -> RelaxSound.entries.forEach { mixer.set(it, levels[it.name] ?: 0f) } }
                mixer.fill(chunk)
                if (mixer.masterWanted == 0f && mixer.isSilent) break
                if (track.write(chunk, 0, chunk.size, AudioTrack.WRITE_BLOCKING) < 0) break
            }
        } catch (e: Exception) {
            Log.w("BitChordRelax", "Sounds stopped", e)
        } finally {
            runCatching { track?.stop() }
            track?.release()
            awake?.takeIf { it.isHeld }?.release()
            Relax.ended()
            stopSelf()
        }
    }

    override fun onDestroy() {
        ending = true
        super.onDestroy()
    }

    private fun showNotification() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.personal_relax), NotificationManager.IMPORTANCE_LOW),
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(getString(R.string.personal_relax))
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(this, 5, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            .addAction(
                0,
                getString(R.string.personal_alarm_stop),
                PendingIntent.getService(
                    this, 6, Intent(this, RelaxService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        ServiceCompat.startForeground(this, NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
    }

    private companion object {
        const val ACTION_STOP = "stop"
        const val CHANNEL = "personal_relax"
        const val NOTIFICATION = 7302
        const val RATE = 44_100
        const val LONGEST_MS = 12 * 3_600_000L
    }
}
