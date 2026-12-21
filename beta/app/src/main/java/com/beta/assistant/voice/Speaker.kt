package com.beta.assistant.voice

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.beta.assistant.Prefs
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Offline text-to-speech in Hindi (falls back to the phone's default voice).
 * Fail-safe: whatever happens to the voice (no engine, error, stuck), [say]'s callback always runs,
 * because actions like "call Rahul" happen in that callback.
 */
class Speaker(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var ready = false
    @Volatile private var failed = false
    private val pending = mutableListOf<Pair<String, (() -> Unit)?>>()
    private val callbacks = ConcurrentHashMap<String, () -> Unit>()

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post {
            if (status == TextToSpeech.SUCCESS) {
                val hi = Locale("hi", "IN")
                if (tts.isLanguageAvailable(hi) >= TextToSpeech.LANG_AVAILABLE) tts.language = hi
                tts.setSpeechRate(1.05f)
                ready = true
            } else {
                failed = true
                Prefs.log("tts: no voice engine on this phone (status $status)")
            }
            val queued = pending.toList()
            pending.clear()
            queued.forEach { (t, cb) -> say(t, cb) }
        }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) {}
            override fun onDone(id: String) = finish(id)
            @Deprecated("Deprecated in Java")
            override fun onError(id: String) = finish(id)
            override fun onError(id: String, code: Int) = finish(id)
            override fun onStop(id: String, interrupted: Boolean) = finish(id)
        })
        // If the engine never even answers (broken / missing), give up after 4 s.
        main.postDelayed({
            if (!ready && !failed) {
                failed = true
                Prefs.log("tts: engine did not start")
                val queued = pending.toList(); pending.clear()
                queued.forEach { (_, cb) -> cb?.invoke() }
            }
        }, 4000)
    }

    private fun finish(id: String) {
        callbacks.remove(id)?.let { main.post(it) }
    }

    /** Speak, then run [then] on the main thread when finished (or immediately if there is no voice). */
    fun say(text: String, then: (() -> Unit)? = null) {
        if (failed) {
            then?.let { main.post(it) }
            return
        }
        if (!ready) {
            pending += text to then
            return
        }
        val id = UUID.randomUUID().toString()
        if (then != null) {
            callbacks[id] = then
            // Safety net: never wait longer than the sentence could possibly take.
            main.postDelayed({ finish(id) }, 2500L + text.length * 110L)
        }
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id) != TextToSpeech.SUCCESS) finish(id)
    }

    fun stop() {
        if (ready) tts.stop()
    }
}
