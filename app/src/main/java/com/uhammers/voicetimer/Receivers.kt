package com.uhammers.voicetimer

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

/** Fired by AlarmManager when the timer ends. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (TimerState.endAt(context) == 0L) return // cancelled
        TimerState.clear(context)
        context.getSystemService(NotificationManager::class.java).cancel(TimerScheduler.NOTIF_TIMER)
        context.startForegroundService(Intent(context, AlarmService::class.java))
    }
}

/** Buttons on the notifications: cancel, stop, +1 minute, +5 minutes. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            TimerScheduler.ACTION_CANCEL -> TimerScheduler.cancel(context)
            TimerScheduler.ACTION_STOP -> AlarmService.stop(context)
            TimerScheduler.ACTION_SNOOZE_1 -> { AlarmService.stop(context); TimerScheduler.start(context, 60) }
            TimerScheduler.ACTION_SNOOZE_5 -> { AlarmService.stop(context); TimerScheduler.start(context, 300) }
        }
    }
}

/** After a reboot or an app update, put a still-running timer back on the alarm clock. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val endAt = TimerState.endAt(context)
        if (endAt == 0L) return
        if (endAt > System.currentTimeMillis()) {
            TimerScheduler.schedule(context, endAt)
            TimerScheduler.showRunning(context)
        } else {
            // It ended while the phone was off: ring now so it is not missed.
            TimerState.clear(context)
            try {
                context.startForegroundService(Intent(context, AlarmService::class.java))
            } catch (e: Exception) { }
        }
    }
}

/** Result of installing an update. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try { context.startActivity(confirm) } catch (e: Exception) { }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.setStatus(context, null)
            else -> Updater.setStatus(
                context,
                "העדכון נכשל: " + (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "")
            )
        }
    }
}
