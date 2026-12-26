package com.music.bitchord.personal

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.music.bitchord.MainActivity
import com.music.bitchord.R
import com.music.bitchord.playback.PlaybackService
import com.music.bitchord.playback.playSongs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * The alarm going off: music that comes up slowly, and the phone's own alarm
 * tone if there is no music to be had. A wake-up that depends on a network has
 * to have something that doesn't.
 */
class WakeAlarmService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ringing: Job? = null
    private var connection: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var tone: MediaPlayer? = null
    private var volumeBefore: Int? = null
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        showNotification()
        when (intent?.action) {
            ACTION_RING -> if (ringing?.isActive != true) ringing = scope.launch { ring() }
            ACTION_SNOOZE -> {
                silence()
                WakeAlarms.snooze(this)
                stopSelf()
            }
            else -> {
                silence()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun ring() {
        awake = getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bitchord:alarm")
            ?.apply { acquire(LONGEST_MS) }
        val alarm = Personal.prefs.alarm
        val audio = getSystemService(AudioManager::class.java)
        val most = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val goal = (most * alarm.volume).roundToInt().coerceIn(1, most)
        volumeBefore = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        setVolume(audio, 1)

        val playing = withTimeoutOrNull(MUSIC_WAIT_MS) { startMusic(alarm) } ?: false
        if (!playing) startTone()

        // The tone keeps to the alarm volume the phone already has; the music climbs.
        if (playing) {
            val steps = (goal - 1).coerceAtLeast(1)
            for (step in 1..goal) {
                setVolume(audio, step)
                delay(alarm.rampSeconds * 1000L / steps)
            }
            // The network going away a minute later must not end the alarm quietly.
            delay(CHECK_AFTER_MS)
            if (controller?.playWhenReady == true && controller?.isPlaying == false) startTone()
        }
        delay(LONGEST_MS - alarm.rampSeconds * 1000L)
        if (tone != null) silence()
        stopSelf()
    }

    /** Suspends until music is really heard. */
    private suspend fun startMusic(alarm: WakeAlarm): Boolean {
        return try {
            val future = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
            connection = future
            val player = future.await()
            controller = player
            val songs = alarm.browseId?.let { PlaylistSongs.load(it).getOrNull() }.orEmpty()
            val allowed = Personal.gate().filter(songs)
            if (allowed.isNotEmpty()) {
                player.playSongs(allowed.shuffled(), 0)
            } else {
                if (player.mediaItemCount == 0) return false
                player.prepare()
                player.play()
            }
            while (!player.isPlaying) delay(200)
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "No music for the alarm", e)
            false
        }
    }

    private fun startTone() {
        if (tone != null) return
        controller?.pause()
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        tone = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                setDataSource(this@WakeAlarmService, uri)
                isLooping = true
                prepare()
                start()
            }
        }.onFailure { Log.e(TAG, "No alarm tone either", it) }.getOrNull()
    }

    private fun setVolume(audio: AudioManager, step: Int) {
        // Do not disturb can refuse this; the alarm rings on at the volume there is.
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0) }
    }

    /** Everything quiet again, and the volume where the night left it. */
    private fun silence() {
        ringing?.cancel()
        tone?.run { runCatching { stop() }; release() }
        tone = null
        controller?.pause()
        volumeBefore?.let { setVolume(getSystemService(AudioManager::class.java), it) }
        volumeBefore = null
    }

    override fun onDestroy() {
        scope.cancel()
        tone?.release()
        connection?.let(MediaController::releaseFuture)
        awake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun showNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.personal_alarm), NotificationManager.IMPORTANCE_HIGH).apply {
                // The alarm makes its own sound.
                setSound(null, null)
                enableVibration(true)
            },
        )
        fun action(name: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, WakeAlarmService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(getString(R.string.personal_alarm_ringing))
            .setContentText(Personal.prefs.alarm.title)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            .addAction(0, getString(R.string.personal_alarm_stop), action(ACTION_STOP, 3))
            .addAction(0, getString(R.string.personal_alarm_snooze), action(ACTION_SNOOZE, 4))
            .build()
        ServiceCompat.startForeground(this, NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
    }

    companion object {
        const val ACTION_RING = "ring"
        const val ACTION_STOP = "stop"
        const val ACTION_SNOOZE = "snooze"
        private const val TAG = "BitChordAlarm"
        private const val CHANNEL = "personal_alarm"
        private const val NOTIFICATION = 7301
        private const val MUSIC_WAIT_MS = 20_000L
        private const val CHECK_AFTER_MS = 5_000L
        private const val LONGEST_MS = 15 * 60_000L
    }
}
