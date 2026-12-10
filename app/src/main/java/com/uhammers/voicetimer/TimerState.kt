package com.uhammers.voicetimer

import android.content.Context
import android.content.SharedPreferences

/** The single timer, kept in SharedPreferences so it survives the app being closed. */
object TimerState {
    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences("timer", Context.MODE_PRIVATE)

    fun endAt(c: Context): Long = prefs(c).getLong("endAt", 0L)
    fun totalSec(c: Context): Int = prefs(c).getInt("total", 0)
    fun lastTotalSec(c: Context): Int = prefs(c).getInt("lastTotal", 0)

    fun isRunning(c: Context): Boolean = endAt(c) > System.currentTimeMillis()

    fun set(c: Context, endAt: Long, totalSec: Int) {
        prefs(c).edit().putLong("endAt", endAt).putInt("total", totalSec)
            .putInt("lastTotal", totalSec).apply()
    }

    fun clear(c: Context) {
        prefs(c).edit().putLong("endAt", 0L).putInt("total", 0).apply()
    }
}
