package com.uhammers.voicetimer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Auto-update from this repo's GitHub Releases.
 * Every time the app opens (at most every 15 minutes) it reads the latest release; if its
 * tag (v<build number>) is newer than this build, it downloads the APK and installs it.
 * Never while a timer is running or ringing, so an update can't lose an alarm.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/uhammers/voice-timer/releases/latest"
    private const val MIN_INTERVAL_MS = 15 * 60 * 1000L

    const val NEED_PERMISSION = "need_permission"

    @Volatile private var busy = false

    private fun prefs(c: Context) = c.getSharedPreferences("updater", Context.MODE_PRIVATE)

    fun status(c: Context): String? = prefs(c).getString("status", null)

    fun setStatus(c: Context, s: String?) {
        prefs(c).edit().putString("status", s).apply()
    }

    /** Runs in the background; [onChange] is called (on a background thread) when the status changes. */
    fun check(c: Context, force: Boolean, onChange: () -> Unit) {
        val app = c.applicationContext
        if (busy) return
        if (TimerState.isRunning(app) || AlarmService.ringing) return
        val now = System.currentTimeMillis()
        if (!force && now - prefs(app).getLong("lastCheck", 0L) < MIN_INTERVAL_MS) return
        busy = true
        Thread {
            try {
                prefs(app).edit().putLong("lastCheck", now).apply()
                val release = JSONObject(httpText(LATEST))
                val tag = release.optString("tag_name").removePrefix("v").toIntOrNull() ?: return@Thread
                if (tag <= BuildConfig.VERSION_CODE) {
                    if (status(app) != null) { setStatus(app, null); onChange() }
                    return@Thread
                }
                val assets = release.optJSONArray("assets") ?: return@Thread
                var apkUrl: String? = null
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk")) apkUrl = a.optString("browser_download_url")
                }
                if (apkUrl == null) return@Thread

                if (!app.packageManager.canRequestPackageInstalls()) {
                    setStatus(app, NEED_PERMISSION); onChange(); return@Thread
                }
                setStatus(app, "מוריד עדכון (גרסה $tag)…"); onChange()
                val file = File(app.cacheDir, "update.apk")
                download(apkUrl, file)
                if (TimerState.isRunning(app) || AlarmService.ringing) {
                    setStatus(app, null); onChange(); return@Thread
                }
                setStatus(app, "מתקין עדכון… האפליקציה תיסגר לרגע"); onChange()
                install(app, file)
            } catch (e: Exception) {
                setStatus(app, null); onChange()
            } finally {
                busy = false
            }
        }.start()
    }

    private fun open(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "voice-timer-app")
        return conn
    }

    private fun httpText(url: String): String {
        val conn = open(url)
        try {
            if (conn.responseCode != 200) throw RuntimeException("HTTP " + conn.responseCode)
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun download(url: String, out: File) {
        var u = url
        // Follow redirects by hand too (GitHub sends release files to another host).
        for (i in 0 until 5) {
            val conn = open(u)
            conn.setRequestProperty("Accept", "application/octet-stream")
            conn.instanceFollowRedirects = false
            val code = conn.responseCode
            if (code in 300..399) {
                u = conn.getHeaderField("Location") ?: throw RuntimeException("redirect without location")
                conn.disconnect()
                continue
            }
            if (code != 200) { conn.disconnect(); throw RuntimeException("HTTP $code") }
            out.delete()
            conn.inputStream.use { input -> out.outputStream().use { input.copyTo(it) } }
            conn.disconnect()
            return
        }
        throw RuntimeException("too many redirects")
    }

    private fun install(c: Context, apk: File) {
        val installer = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(c.packageName)
        if (Build.VERSION.SDK_INT >= 31) {
            // After the first update, Android 12+ lets the app update itself without asking.
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pi = PendingIntent.getBroadcast(c, 30, Intent(c, UpdateReceiver::class.java), flags)
            session.commit(pi.intentSender)
        }
    }
}
