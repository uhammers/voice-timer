package com.uhammers.voicetimer

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity(), RecognitionListener {

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private lateinit var subtitle: TextView
    private lateinit var idleGroup: LinearLayout
    private lateinit var micCircle: FrameLayout
    private lateinit var micLabel: TextView
    private lateinit var runningGroup: FrameLayout
    private lateinit var ring: RingView
    private lateinit var countdown: TextView
    private lateinit var ofText: TextView
    private lateinit var endsText: TextView
    private lateinit var heardCard: LinearLayout
    private lateinit var heardText: TextView
    private lateinit var resultText: TextView
    private lateinit var examples: LinearLayout
    private lateinit var runningButtons: LinearLayout
    private lateinit var smallMic: FrameLayout
    private lateinit var permBanner: Button
    private lateinit var updateBanner: Button

    private val ticker = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 250)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        TimerScheduler.ensureChannels(this)
        setContentView(buildUi())

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("he", "IL")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }

        val needed = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            needed += Manifest.permission.RECORD_AUDIO
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            needed += Manifest.permission.POST_NOTIFICATIONS
        if (needed.isNotEmpty()) requestPermissions(needed.toTypedArray(), 1)
    }

    // ---------- UI ----------

    private fun buildUi(): View {
        val c = this
        val root = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Ui.BG)
            val p = Ui.dp(c, 24)
            setPadding(p, Ui.dp(c, 32), p, Ui.dp(c, 20))
        }
        Edge.applyInsets(root)

        root.addView(Ui.text(c, "טיימר קולי", 32f, Ui.TEXT, bold = true))
        subtitle = Ui.text(c, "לחצו על המיקרופון ואמרו \"טיימר ל...\"", 16f, Ui.MUTED)
        root.addView(subtitle)

        // Middle area: either the big mic, or the countdown ring.
        val middle = FrameLayout(c)
        idleGroup = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        micCircle = micButton(176, 72)
        micCircle.setOnClickListener { onMicPressed() }
        idleGroup.addView(micCircle, LinearLayout.LayoutParams(Ui.dp(c, 176), Ui.dp(c, 176)))
        micLabel = Ui.text(c, "לחצו ודברו", 18f, Ui.TEXT).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 24), 0, 0) }
        idleGroup.addView(micLabel)
        middle.addView(idleGroup, FrameLayout.LayoutParams(-1, -1))

        runningGroup = FrameLayout(c)
        ring = RingView(c)
        runningGroup.addView(ring, FrameLayout.LayoutParams(Ui.dp(c, 280), Ui.dp(c, 280), Gravity.CENTER))
        val inner = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        countdown = Ui.text(c, "00:00", 60f, Ui.TEXT, bold = true).apply {
            gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_LTR
            fontFeatureSettings = "tnum"
        }
        ofText = Ui.text(c, "", 15f, Ui.MUTED).apply { gravity = Gravity.CENTER }
        endsText = Ui.text(c, "", 15f, Ui.MUTED).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(c, 4), 0, 0) }
        inner.addView(countdown); inner.addView(ofText); inner.addView(endsText)
        runningGroup.addView(inner, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        middle.addView(runningGroup, FrameLayout.LayoutParams(-1, -1))
        root.addView(middle, Ui.lp(-1, 0, 1f))

        // What was heard.
        heardCard = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(Ui.SURFACE, Ui.dp(c, 20).toFloat())
            val p = Ui.dp(c, 18)
            setPadding(p, p, p, p)
            visibility = View.GONE
        }
        heardCard.addView(Ui.text(c, "שמעתי", 13f, Ui.MUTED))
        heardText = Ui.text(c, "", 22f, Ui.TEXT, bold = true)
        resultText = Ui.text(c, "", 16f, Ui.ACCENT_TEXT, bold = true).apply { setPadding(0, Ui.dp(c, 6), 0, 0) }
        heardCard.addView(heardText); heardCard.addView(resultText)
        root.addView(heardCard, Ui.lp(-1, -2).apply { bottomMargin = Ui.dp(c, 12) })

        // Examples (idle only).
        examples = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        examples.addView(Ui.text(c, "לדוגמה", 14f, Ui.MUTED).apply { setPadding(0, 0, 0, Ui.dp(c, 8)) })
        val rows = listOf(listOf("טיימר ל-40 דקות", "טיימר לעשר דקות"), listOf("טיימר לשעה", "טיימר לחצי שעה"))
        for (r in rows) {
            val row = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
            for (label in r) {
                val chip = Ui.text(c, label, 15f, Ui.TEXT).apply {
                    background = Ui.rounded(Ui.SURFACE, Ui.dp(c, 999).toFloat())
                    setPadding(Ui.dp(c, 14), Ui.dp(c, 10), Ui.dp(c, 14), Ui.dp(c, 10))
                }
                row.addView(chip, Ui.lp(-2, -2).apply { marginEnd = Ui.dp(c, 8); bottomMargin = Ui.dp(c, 8) })
            }
            examples.addView(row)
        }
        root.addView(examples)

        // Running: cancel + small mic.
        runningButtons = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val cancel = Ui.button(c, "בטל טיימר", Ui.BG, Ui.TEXT, 56, 17f, Ui.dp(c, 1), Ui.LINE)
        cancel.setOnClickListener { cancelTimer(spoken = false) }
        runningButtons.addView(cancel, Ui.lp(0, Ui.dp(c, 56), 1f).apply { marginEnd = Ui.dp(c, 12) })
        smallMic = micButton(56, 26, rounded = true)
        smallMic.contentDescription = "פקודה קולית"
        smallMic.setOnClickListener { onMicPressed() }
        runningButtons.addView(smallMic, Ui.lp(Ui.dp(c, 56), Ui.dp(c, 56)))
        root.addView(runningButtons)

        permBanner = Ui.button(c, "", Ui.SURFACE, Ui.ACCENT_TEXT, 48, 14f).apply { visibility = View.GONE }
        root.addView(permBanner, Ui.lp(-1, -2).apply { topMargin = Ui.dp(c, 12) })
        updateBanner = Ui.button(c, "", Ui.SURFACE, Ui.TEXT, 48, 14f).apply { visibility = View.GONE }
        root.addView(updateBanner, Ui.lp(-1, -2).apply { topMargin = Ui.dp(c, 8) })
        return root
    }

    private fun micButton(sizeDp: Int, iconDp: Int, rounded: Boolean = false): FrameLayout {
        val c = this
        return FrameLayout(c).apply {
            background = if (rounded) Ui.rounded(Ui.ACCENT, Ui.dp(c, 18).toFloat()) else Ui.oval(Ui.ACCENT)
            contentDescription = "התחל להקשיב"
            isClickable = true
            isFocusable = true
            val icon = ImageView(c).apply { setImageResource(R.drawable.ic_mic) }
            addView(icon, FrameLayout.LayoutParams(Ui.dp(c, iconDp), Ui.dp(c, iconDp), Gravity.CENTER))
            minimumWidth = Ui.dp(c, sizeDp)
            minimumHeight = Ui.dp(c, sizeDp)
        }
    }

    private fun render() {
        val running = TimerState.isRunning(this)
        idleGroup.visibility = if (running && !listening) View.GONE else View.VISIBLE
        runningGroup.visibility = if (running && !listening) View.VISIBLE else View.GONE
        examples.visibility = if (!running && !listening && heardCard.visibility != View.VISIBLE) View.VISIBLE else View.GONE
        runningButtons.visibility = if (running && !listening) View.VISIBLE else View.GONE
        if (running) {
            val endAt = TimerState.endAt(this)
            val left = endAt - System.currentTimeMillis()
            val total = TimerState.totalSec(this)
            countdown.text = HebrewParser.clock(left)
            ofText.text = "מתוך " + HebrewParser.describe(total)
            endsText.text = "יסתיים ב-" + TimerScheduler.timeOfDay(endAt)
            ring.progress = if (total > 0) left / (total * 1000f) else 0f
        }
        subtitle.text = when {
            listening -> "דברו עכשיו…"
            running -> "לביטול: לחצו על המיקרופון ואמרו \"בטל טיימר\""
            else -> "לחצו על המיקרופון ואמרו \"טיימר ל...\""
        }
        micLabel.text = if (listening) "מקשיב…" else "לחצו ודברו"
        renderBanners()
    }

    private fun renderBanners() {
        val nm = getSystemService(NotificationManager::class.java)
        when {
            Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent() -> {
                permBanner.text = "אפשרו \"התראות במסך מלא\" כדי שמסך ההתראה יופיע גם כשהטלפון נעול"
                permBanner.setOnClickListener {
                    startActivitySafe(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
                }
                permBanner.visibility = View.VISIBLE
            }
            else -> permBanner.visibility = View.GONE
        }
        val st = Updater.status(this)
        when {
            st == null -> updateBanner.visibility = View.GONE
            st == Updater.NEED_PERMISSION -> {
                updateBanner.text = "יש עדכון. לחצו כאן ואשרו \"התקנת אפליקציות לא מוכרות\" לעדכון אוטומטי"
                updateBanner.setOnClickListener {
                    startActivitySafe(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                }
                updateBanner.visibility = View.VISIBLE
            }
            else -> {
                updateBanner.text = st
                updateBanner.setOnClickListener(null)
                updateBanner.visibility = View.VISIBLE
            }
        }
    }

    private fun startActivitySafe(i: Intent) {
        try { startActivity(i) } catch (e: Exception) {
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (e2: Exception) { }
        }
    }

    override fun onResume() {
        super.onResume()
        if (AlarmService.ringing) {
            startActivity(Intent(this, AlarmActivity::class.java))
        }
        handler.post(ticker)
        Updater.check(this, force = false) { runOnUiThread { renderBanners() } }
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    // ---------- Voice ----------

    private fun onMicPressed() {
        if (listening) { recognizer?.stopListening(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 2)
            return
        }
        tts?.stop()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            useSystemDialog(intent)
            return
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { it.setRecognitionListener(this) }
        }
        listening = true
        heardCard.visibility = View.GONE
        render()
        recognizer?.startListening(intent)
    }

    private fun useSystemDialog(intent: Intent) {
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, 7)
        } catch (e: Exception) {
            showHeard("", "לא נמצא זיהוי דיבור בטלפון. התקינו את אפליקציית Google.")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 7 && resultCode == RESULT_OK) {
            handleSpeech(data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) ?: arrayListOf())
        }
    }

    private fun stopListeningUi() {
        listening = false
        micCircle.scaleX = 1f; micCircle.scaleY = 1f
        render()
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {
        val s = 1f + (rmsdB.coerceIn(0f, 10f) / 40f)
        micCircle.scaleX = s; micCircle.scaleY = s
    }
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    override fun onPartialResults(partialResults: Bundle?) {
        val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
        if (p.isNotBlank()) {
            heardText.text = "\"$p\""
            resultText.text = ""
            heardCard.visibility = View.VISIBLE
        }
    }

    override fun onResults(results: Bundle?) {
        stopListeningUi()
        handleSpeech(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf())
    }

    override fun onError(error: Int) {
        stopListeningUi()
        val msg = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "לא שמעתי. לחצו ונסו שוב."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "צריך הרשאת מיקרופון."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "אין חיבור לאינטרנט לזיהוי הדיבור."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "הזיהוי עסוק, נסו שוב."
            else -> null
        }
        if (msg == null) {
            // Unexpected (for example Hebrew not supported by the phone's default recognizer):
            // fall back to Google's speech dialog.
            recognizer?.destroy(); recognizer = null
            useSystemDialog(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "אמרו: טיימר ל...")
            })
            return
        }
        showHeard("", msg)
    }

    private fun handleSpeech(candidates: List<String>) {
        val first = candidates.firstOrNull() ?: ""
        if (TimerState.isRunning(this) && candidates.any { HebrewParser.isCancel(it) && HebrewParser.parse(it) == null }) {
            cancelTimer(spoken = true)
            showHeard(first, "הטיימר בוטל")
            return
        }
        for (cand in candidates) {
            val sec = HebrewParser.parse(cand) ?: continue
            TimerScheduler.start(this, sec)
            val name = HebrewParser.spokenName(sec)
            showHeard(cand, "$name הופעל")
            say("$name הופעל")
            render()
            return
        }
        showHeard(first, "לא הבנתי. נסו: \"טיימר ל-10 דקות\"")
        say("לא הבנתי, נסו שוב")
    }

    private fun showHeard(heard: String, result: String) {
        heardText.text = if (heard.isBlank()) "" else "\"$heard\""
        heardText.visibility = if (heard.isBlank()) View.GONE else View.VISIBLE
        resultText.text = result
        heardCard.visibility = View.VISIBLE
        render()
    }

    private fun cancelTimer(spoken: Boolean) {
        TimerScheduler.cancel(this)
        if (spoken) say("הטיימר בוטל")
        heardCard.visibility = View.GONE
        render()
    }

    private fun say(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "confirm")
    }
}
