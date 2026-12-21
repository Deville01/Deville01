package com.beta.assistant.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.beta.assistant.BetaApp
import com.beta.assistant.Prefs
import com.beta.assistant.R
import com.beta.assistant.control.BetaAccessibilityService
import com.beta.assistant.ui.AssistActivity
import com.beta.assistant.ui.MainActivity
import org.json.JSONObject
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService

/**
 * Always-on, fully offline "Hey Beta" listener.
 * Uses a tiny Vosk model restricted to a 2-word grammar, so it only ever "hears" hey beta or noise.
 * Pauses itself while Beta is handling a command (the mic can only be used by one recognizer).
 */
class WakeWordService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var speech: SpeechService? = null
    private var lastFire = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> { pauseMic(); return START_STICKY }
            ACTION_RESUME -> { resumeMic(); return START_STICKY }
        }
        if (!Prefs.wakeWord || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(NOTIF_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(NOTIF_ID, notification())
        } catch (e: Exception) {
            // Android 14+: a microphone service can't start from the background (e.g. right after boot).
            Prefs.log("wake: foreground start blocked (${e.javaClass.simpleName})")
            stopSelf()
            return START_NOT_STICKY
        }
        if (speech == null) startMic()
        return START_STICKY
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val talk = PendingIntent.getActivity(this, 1, Intent(this, AssistActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, BetaApp.CH_LISTEN)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("\"Hey Beta\" सुन रहा हूँ")
            .setContentText("बिना इंटरनेट • टैप करके सीधे बोलें")
            .setContentIntent(talk)
            .addAction(Notification.Action.Builder(null, "Settings", open).build())
            .setOngoing(true)
            .build()
    }

    private fun startMic() {
        Models.load(this, "model-wake", { model ->
            main.post {
                if (!Prefs.wakeWord) return@post
                try {
                    val rec = Recognizer(model, 16000f, GRAMMAR).apply { setWords(true) }
                    val svc = SpeechService(rec, 16000f)
                    speech = svc
                    svc.startListening(object : RecognitionListener {
                        override fun onPartialResult(h: String) {}
                        override fun onResult(h: String) = check(h, rec)
                        override fun onFinalResult(h: String) {}
                        override fun onTimeout() {}
                        override fun onError(e: Exception) {
                            Prefs.log("wake: mic error ${e.message}")
                            main.postDelayed({ restartMic() }, 3000)
                        }
                    })
                    Prefs.log("wake: listening")
                } catch (e: Exception) {
                    Prefs.log("wake: start failed ${e.message}")
                }
            }
        }, { e -> Prefs.log("wake: model error ${e.message}") })
    }

    /**
     * Fires only at the end of a phrase, and only if Vosk is confident about "hey".
     * Tested: this stops "ठीक है बेटा" / "हे भगवान" / "बेटा खाना खा लो" from waking Beta in most cases.
     */
    private fun check(json: String, rec: Recognizer) {
        if (!isWake(json)) return
        val now = System.currentTimeMillis()
        if (now - lastFire < 2500) return
        lastFire = now
        rec.reset()
        pauseMic()
        val open = Intent(this, AssistActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(AssistActivity.EXTRA_WAKE, true)
        if (Build.VERSION.SDK_INT < 29 || BetaAccessibilityService.instance != null) {
            // An enabled accessibility service is allowed to open screens from the background.
            startActivity(open)
        } else {
            // Otherwise Android only lets us pop up through a full-screen notification (like an incoming call).
            val pi = PendingIntent.getActivity(this, 3, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(9, Notification.Builder(this, BetaApp.CH_ALERT)
                .setSmallIcon(R.drawable.ic_mic).setContentTitle("Beta सुन रहा है…")
                .setCategory(Notification.CATEGORY_CALL).setFullScreenIntent(pi, true).setContentIntent(pi)
                .setAutoCancel(true).setTimeoutAfter(6000).build())
        }
    }

    private fun pauseMic() {
        speech?.let { runCatching { it.stop(); it.shutdown() } }
        speech = null
    }

    private fun resumeMic() {
        if (Prefs.wakeWord && speech == null) startMic()
    }

    private fun restartMic() {
        pauseMic()
        resumeMic()
    }

    override fun onDestroy() {
        pauseMic()
        running = null
        super.onDestroy()
    }

    companion object {
        fun isWake(json: String): Boolean {
            val o = JSONObject(json)
            if (!o.optString("text").contains("hey beta")) return false
            val words = o.optJSONArray("result") ?: return true
            for (i in 0 until words.length() - 1) {
                val a = words.getJSONObject(i); val b = words.getJSONObject(i + 1)
                if (a.optString("word") == "hey" && b.optString("word") == "beta" &&
                    a.optDouble("conf", 1.0) >= 0.7 && b.optDouble("conf", 1.0) >= 0.5) return true
            }
            return false
        }

        private const val NOTIF_ID = 7
        private const val GRAMMAR = "[\"hey beta\", \"[unk]\"]"
        const val ACTION_PAUSE = "pause"
        const val ACTION_RESUME = "resume"
        @Volatile var running: WakeWordService? = null

        fun start(c: Context) {
            if (Prefs.wakeWord) runCatching { c.startForegroundService(Intent(c, WakeWordService::class.java)) }
        }
        fun stop(c: Context) = c.stopService(Intent(c, WakeWordService::class.java))
        fun pause(c: Context) { if (running != null) c.startService(Intent(c, WakeWordService::class.java).setAction(ACTION_PAUSE)) }
        fun resume(c: Context) { if (running != null) c.startService(Intent(c, WakeWordService::class.java).setAction(ACTION_RESUME)) }
    }
}
