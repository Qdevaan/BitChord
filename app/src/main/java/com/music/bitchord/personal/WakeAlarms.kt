package com.music.bitchord.personal

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.music.bitchord.MainActivity
import java.time.LocalDateTime
import java.time.ZoneId

/** Sets the phone's alarm clock to the wake-up alarm, and again whenever the phone forgets it. */
object WakeAlarms {
    fun schedule(context: Context, alarm: WakeAlarm = Personal.prefs.alarm) {
        val at = alarm.next(LocalDateTime.now())?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        set(context, at, WakeAlarmReceiver.ACTION_FIRE)
    }

    fun snooze(context: Context) =
        set(context, System.currentTimeMillis() + SNOOZE_MS, WakeAlarmReceiver.ACTION_AGAIN)

    private fun set(context: Context, at: Long?, action: String) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val fire = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WakeAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null) {
            manager.cancel(fire)
            return
        }
        val show = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        // An alarm clock is the one kind the phone never puts off to save battery.
        runCatching { manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), fire) }
            .onFailure { Log.w("BitChordAlarm", "Could not set the alarm", it) }
    }

    private const val SNOOZE_MS = 9 * 60_000L
}

/** Rings, and sets the alarm anew after a restart, an update or a change of clock. */
class WakeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            ACTION_FIRE -> {
                ring(app)
                // Once only, if it has no days to come round on.
                if (Personal.prefs.alarm.days.isEmpty()) {
                    Personal.editPrefs { it.copy(alarm = it.alarm.copy(on = false)) }
                } else {
                    WakeAlarms.schedule(app)
                }
            }
            ACTION_AGAIN -> {
                ring(app)
                WakeAlarms.schedule(app)
            }
            else -> WakeAlarms.schedule(app)
        }
    }

    private fun ring(context: Context) {
        // Allowed from the background because an exact alarm brought us here.
        runCatching {
            ContextCompat.startForegroundService(
                context, Intent(context, WakeAlarmService::class.java).setAction(WakeAlarmService.ACTION_RING),
            )
        }.onFailure { Log.e("BitChordAlarm", "Could not ring", it) }
    }

    companion object {
        const val ACTION_FIRE = "com.music.bitchord.personal.WAKE"
        const val ACTION_AGAIN = "com.music.bitchord.personal.WAKE_AGAIN"
    }
}
