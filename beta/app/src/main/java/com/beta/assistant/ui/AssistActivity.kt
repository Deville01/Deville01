package com.beta.assistant.ui

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.beta.assistant.BetaApp
import com.beta.assistant.BuildConfig
import com.beta.assistant.Prefs
import com.beta.assistant.R
import com.beta.assistant.control.Executor
import com.beta.assistant.control.Pending
import com.beta.assistant.control.Reply
import com.beta.assistant.core.CommandParser
import com.beta.assistant.voice.CommandListener
import com.beta.assistant.voice.WakeWordService

/** The bottom sheet: beep → listen → understand → act → speak. Asks follow-ups ("kaun sa?", "bhej doon?") in a loop. */
class AssistActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var listener: CommandListener
    private lateinit var executor: Executor
    private lateinit var heard: TextView
    private lateinit var said: TextView
    private lateinit var status: TextView
    private lateinit var mic: ImageView
    private var pulse: ObjectAnimator? = null
    private var pending: Pending? = null
    private var tone: ToneGenerator? = null
    private var listening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        WakeWordService.pause(this)
        getSystemService(android.app.NotificationManager::class.java).cancel(9)
        listener = CommandListener(this)
        executor = Executor(this)
        tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull()
        buildUi()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val typed = if (BuildConfig.DEBUG) intent.getStringExtra("text") else null
        if (typed != null) { intent.removeExtra("text"); handle(typed); return }
        pending = null
        listen()
    }

    override fun onResume() {
        super.onResume()
        // Debug builds only: `adb shell am start -n com.beta.assistant/.ui.AssistActivity --es text "torch jalao"`
        val typed = if (BuildConfig.DEBUG) intent.getStringExtra("text") else null
        if (typed != null) { intent.removeExtra("text"); main.postDelayed({ handle(typed) }, 300); return }
        if (!listening) main.postDelayed({ listen() }, 150)
    }

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
            return
        }
        BetaApp.instance.speaker.stop()
        listening = true
        status.text = if (pending == null) "बोलिए…" else "जवाब दीजिए…"
        heard.text = ""
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
        main.postDelayed({
            listener.start(object : CommandListener.Callback {
                override fun onListening(engine: String) { startPulse() }
                override fun onPartial(text: String) { heard.text = text }
                override fun onResult(text: String) { listening = false; stopPulse(); handle(text) }
                override fun onError(message: String) {
                    listening = false
                    stopPulse()
                    status.text = "माइक दबाकर फिर बोलिए"
                    said.text = message
                    Prefs.log("listen: $message")
                    if (pending != null) pending = null
                    closeSoon(4000)
                }
            })
        }, 180)
    }

    private fun handle(text: String) {
        heard.text = "“$text”"
        status.text = "समझ रहा हूँ…"
        Prefs.log("heard: $text")
        val p = pending
        pending = null
        if (p != null) executor.answer(text, p, ::respond)
        else {
            val cmd = CommandParser.parse(text)
            Prefs.log("→ $cmd")
            executor.run(cmd, ::respond)
        }
    }

    private fun respond(r: Reply) {
        if (isFinishing && r.after == null) return
        said.text = r.text
        if (r.text.isNotBlank()) Prefs.log("← ${r.text}")
        status.text = ""
        pending = r.pending
        val next = {
            r.after?.invoke()
            if (pending != null) listen() else closeSoon(if (r.after != null) 300 else 1200)
        }
        if (r.text.isBlank()) next() else BetaApp.instance.speaker.say(r.text) { main.post(next) }
    }

    private fun closeSoon(ms: Long) {
        main.removeCallbacksAndMessages(CLOSE)
        main.postAtTime({ if (!listening && pending == null) finish() }, CLOSE, android.os.SystemClock.uptimeMillis() + ms)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        if (code == REQ_MIC && results.firstOrNull() == PackageManager.PERMISSION_GRANTED) listen()
        else if (code == REQ_MIC) { said.text = "माइक की परमिशन के बिना मैं सुन नहीं सकता।"; closeSoon(3000) }
    }

    override fun onPause() {
        super.onPause()
        // Leaving the screen (e.g. a call started) → stop the mic but let speech finish.
        if (listening) { listener.stop(); listening = false; stopPulse() }
    }

    override fun onDestroy() {
        listener.stop()
        tone?.release()
        main.removeCallbacksAndMessages(null)
        WakeWordService.resume(this)
        super.onDestroy()
    }

    // ------------------------------------------------------------------ UI

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val root = FrameLayout(this).apply { setOnClickListener { finish() } }
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.panel_bg)
            setPadding(dp(24), dp(20), dp(24), dp(28))
            isClickable = true // don't close when tapping the sheet itself
        }
        val title = TextView(this).apply { text = "Beta"; setTextColor(Color.parseColor("#B39DFF")); textSize = 14f; letterSpacing = 0.2f }
        status = TextView(this).apply { setTextColor(Color.parseColor("#9A9AB0")); textSize = 15f; setPadding(0, dp(6), 0, 0) }
        heard = TextView(this).apply { setTextColor(Color.WHITE); textSize = 22f; gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0) }
        said = TextView(this).apply { setTextColor(Color.parseColor("#D7CCFF")); textSize = 17f; gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(16)) }
        mic = ImageView(this).apply {
            setImageResource(R.drawable.ic_mic)
            setBackgroundResource(R.drawable.mic_bg)
            setPadding(dp(18), dp(18), dp(18), dp(18))
            contentDescription = "बोलें"
            setOnClickListener { if (!listening) { pending = null; listen() } }
        }
        sheet.addView(title); sheet.addView(status); sheet.addView(heard); sheet.addView(said)
        sheet.addView(mic, LinearLayout.LayoutParams(dp(72), dp(72)))
        root.addView(sheet, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        setContentView(root)
    }

    private fun startPulse() {
        pulse = ObjectAnimator.ofFloat(mic, View.SCALE_X, 1f, 1.15f).apply {
            duration = 550; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
            addUpdateListener { mic.scaleY = mic.scaleX }
            start()
        }
    }

    private fun stopPulse() {
        pulse?.cancel(); pulse = null
        mic.scaleX = 1f; mic.scaleY = 1f
    }

    companion object {
        const val EXTRA_WAKE = "wake"
        private const val REQ_MIC = 5
        private val CLOSE = Any()
    }
}
