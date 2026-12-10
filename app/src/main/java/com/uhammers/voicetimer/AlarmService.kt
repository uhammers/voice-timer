package com.uhammers.voicetimer

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager

/**
 * Plays the alarm on the phone's ALARM stream (rings even in silent mode, at alarm volume)
 * and keeps ringing until "עצור" is pressed (safety stop after 30 minutes).
 */
class AlarmService : Service() {

    companion object {
        @Volatile var ringing = false
            private set

        fun stop(c: Context) {
            c.stopService(Intent(c, AlarmService::class.java))
        }
    }

    private var player: MediaPlayer? = null
    private var ringtone: Ringtone? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ringing = true
        TimerScheduler.ensureChannels(this)
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(TimerScheduler.NOTIF_ALARM, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(TimerScheduler.NOTIF_ALARM, notif)
        }
        if (player == null && ringtone == null) startSound()
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ stopSelf() }, 30 * 60 * 1000L)
        // Also try to bring the alarm screen up directly (works while the app is in front).
        try {
            startActivity(Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { }
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        val full = PendingIntent.getActivity(
            this, 20, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        fun action(title: String, act: String, code: Int) =
            Notification.Action.Builder(null as Icon?, title, TimerScheduler.actionPI(this, act, code)).build()
        val total = TimerState.lastTotalSec(this)
        return Notification.Builder(this, TimerScheduler.CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("הזמן נגמר")
            .setContentText(if (total > 0) "טיימר של " + HebrewParser.describe(total) else "הטיימר הסתיים")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(action("עצור", TimerScheduler.ACTION_STOP, 21))
            .addAction(action("עוד דקה", TimerScheduler.ACTION_SNOOZE_1, 22))
            .addAction(action("עוד 5 דקות", TimerScheduler.ACTION_SNOOZE_5, 23))
            .build()
    }

    private fun startSound() {
        try {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "voicetimer:alarm")
                .also { it.acquire(30 * 60 * 1000L) }
        } catch (e: Exception) { }
        val audio = getSystemService(AudioManager::class.java)
        try {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (audio.getStreamVolume(AudioManager.STREAM_ALARM) < max * 6 / 10) {
                audio.setStreamVolume(AudioManager.STREAM_ALARM, max * 8 / 10, 0)
            }
        } catch (e: Exception) { }

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val uris = listOfNotNull(
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        )
        for (uri in uris) {
            try {
                val mp = MediaPlayer()
                mp.setAudioAttributes(attrs)
                mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
                mp.setDataSource(this, uri)
                mp.isLooping = true
                mp.prepare()
                mp.start()
                player = mp
                return
            } catch (e: Exception) { }
        }
        // Last resort.
        try {
            val r = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            r.audioAttributes = attrs
            if (Build.VERSION.SDK_INT >= 28) r.isLooping = true
            r.play()
            ringtone = r
        } catch (e: Exception) { }
    }

    override fun onDestroy() {
        ringing = false
        handler.removeCallbacksAndMessages(null)
        try { player?.stop() } catch (e: Exception) { }
        player?.release()
        player = null
        try { ringtone?.stop() } catch (e: Exception) { }
        ringtone = null
        try { wakeLock?.let { if (it.isHeld) it.release() } } catch (e: Exception) { }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
