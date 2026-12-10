package com.uhammers.voicetimer

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimerScheduler {
    const val CHANNEL_TIMER = "timer_running"
    const val CHANNEL_ALARM = "timer_alarm"
    const val NOTIF_TIMER = 1
    const val NOTIF_ALARM = 2

    const val ACTION_CANCEL = "com.uhammers.voicetimer.CANCEL"
    const val ACTION_STOP = "com.uhammers.voicetimer.STOP"
    const val ACTION_SNOOZE_1 = "com.uhammers.voicetimer.SNOOZE_1"
    const val ACTION_SNOOZE_5 = "com.uhammers.voicetimer.SNOOZE_5"

    fun ensureChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val running = NotificationChannel(CHANNEL_TIMER, "טיימר פועל", NotificationManager.IMPORTANCE_LOW)
        running.setShowBadge(false)
        // The alarm sound itself is played by AlarmService on the alarm stream, so the
        // channel stays silent and only provides the full-screen / heads-up alert.
        val alarm = NotificationChannel(CHANNEL_ALARM, "הזמן נגמר", NotificationManager.IMPORTANCE_HIGH)
        alarm.setSound(null, null)
        alarm.enableVibration(false)
        alarm.setBypassDnd(true)
        alarm.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        nm.createNotificationChannel(running)
        nm.createNotificationChannel(alarm)
    }

    /** Starts (or replaces) the one timer. */
    fun start(c: Context, seconds: Int) {
        val endAt = System.currentTimeMillis() + seconds * 1000L
        TimerState.set(c, endAt, seconds)
        schedule(c, endAt)
        showRunning(c)
    }

    fun cancel(c: Context) {
        c.getSystemService(AlarmManager::class.java).cancel(firePI(c))
        TimerState.clear(c)
        c.getSystemService(NotificationManager::class.java).cancel(NOTIF_TIMER)
    }

    fun schedule(c: Context, endAt: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        val show = PendingIntent.getActivity(
            c, 2, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        try {
            // An "alarm clock" alarm: exact, wakes the phone from deep sleep, and is
            // treated by Android (and Samsung) like the built-in clock app's alarms.
            am.setAlarmClock(AlarmManager.AlarmClockInfo(endAt, show), firePI(c))
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, firePI(c))
        }
    }

    private fun firePI(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 1, Intent(c, AlarmReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun actionPI(c: Context, action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        c, code, Intent(c, ActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun timeOfDay(ms: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))

    fun showRunning(c: Context) {
        val endAt = TimerState.endAt(c)
        if (endAt <= System.currentTimeMillis()) return
        ensureChannels(c)
        val open = PendingIntent.getActivity(
            c, 3, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(c, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(HebrewParser.spokenName(TimerState.totalSec(c)))
            .setContentText("יסתיים ב-" + timeOfDay(endAt))
            .setWhen(endAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setContentIntent(open)
            .addAction(
                Notification.Action.Builder(
                    null as Icon?, "בטל טיימר", actionPI(c, ACTION_CANCEL, 10)
                ).build()
            )
            .build()
        try {
            c.getSystemService(NotificationManager::class.java).notify(NOTIF_TIMER, n)
        } catch (e: SecurityException) {
            // Notifications not allowed: the timer still rings.
        }
    }
}
