package com.uhammers.voicetimer

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout

/** Full-screen orange "הזמן נגמר" screen, shown over the lock screen. */
class AlarmActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private val watcher = object : Runnable {
        override fun run() {
            if (!AlarmService.ringing) { finish(); return }
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Ui.ACCENT
        window.navigationBarColor = Ui.ACCENT

        val c = this
        val dark = Ui.BG
        val root = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Ui.ACCENT)
            val p = Ui.dp(c, 24)
            setPadding(p, Ui.dp(c, 32), p, Ui.dp(c, 24))
        }
        Edge.applyInsets(root)

        root.addView(Ui.text(c, "מצלצל בעוצמה מלאה", 15f, dark))

        val middle = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val total = TimerState.lastTotalSec(c)
        middle.addView(Ui.text(c, "הזמן נגמר", 48f, dark, bold = true).apply { gravity = Gravity.CENTER })
        middle.addView(
            Ui.text(c, if (total > 0) "טיימר של " + HebrewParser.describe(total) else "", 20f, dark)
                .apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 12), 0, 0) }
        )
        root.addView(middle, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val stop = Ui.button(c, "עצור", dark, Ui.TEXT, 88, 28f)
        stop.setOnClickListener { AlarmService.stop(c); finish() }
        root.addView(stop, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(c, 88)))

        val row = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(c, 16), 0, Ui.dp(c, 16))
        }
        val plus1 = Ui.button(c, "עוד דקה", Ui.ACCENT, dark, 56, 17f, Ui.dp(c, 2), dark)
        val plus5 = Ui.button(c, "עוד 5 דקות", Ui.ACCENT, dark, 56, 17f, Ui.dp(c, 2), dark)
        plus1.setOnClickListener { snooze(60) }
        plus5.setOnClickListener { snooze(300) }
        val l1 = Ui.lp(0, Ui.dp(c, 56), 1f).apply { marginEnd = Ui.dp(c, 12) }
        row.addView(plus1, l1)
        row.addView(plus5, Ui.lp(0, Ui.dp(c, 56), 1f))
        root.addView(row)

        root.addView(Ui.text(c, "מצלצל גם כשהמסך נעול, עד שלוחצים \"עצור\"", 14f, dark).apply { gravity = Gravity.CENTER },
            Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        setContentView(root)
    }

    private fun snooze(sec: Int) {
        AlarmService.stop(this)
        TimerScheduler.start(this, sec)
        finish()
    }

    override fun onResume() {
        super.onResume()
        handler.postDelayed(watcher, 1500)
    }

    override fun onPause() {
        handler.removeCallbacks(watcher)
        super.onPause()
    }
}
