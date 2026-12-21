package com.beta.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.beta.assistant.Prefs
import org.json.JSONObject
import org.vosk.Recognizer
import org.vosk.android.SpeechService

/**
 * Hears ONE command, fully offline.
 * 1st choice: the phone's own on-device recognizer (best Hindi/Hinglish accuracy, Android 12+ with offline Hindi pack).
 * Fallback:   Vosk small Hindi model bundled in the app (works on any phone, no download).
 */
class CommandListener(private val context: Context) {
    interface Callback {
        fun onListening(engine: String)
        fun onPartial(text: String)
        fun onResult(text: String)
        fun onError(message: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private var android: SpeechRecognizer? = null
    private var vosk: SpeechService? = null
    private var done = false

    fun start(cb: Callback) {
        stop()
        done = false
        val useAndroid = Prefs.engine != "vosk" && Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        if (useAndroid) startAndroid(cb) else startVosk(cb)
    }

    private fun startAndroid(cb: Callback) {
        if (Build.VERSION.SDK_INT < 31) return startVosk(cb)
        val sr = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        android = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) = cb.onListening("phone")
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(t: Int, p: Bundle?) {}
            override fun onPartialResults(p: Bundle) {
                p.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { if (it.isNotBlank()) cb.onPartial(it) }
            }
            override fun onResults(r: Bundle) {
                if (done) return
                done = true
                val text = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isBlank()) cb.onError("कुछ सुनाई नहीं दिया") else cb.onResult(text)
            }
            override fun onError(code: Int) {
                if (done) return
                when (code) {
                    // No offline Hindi pack / language not available on this phone → use the bundled Vosk model
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                    SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_CLIENT -> {
                        stopAndroid()
                        startVosk(cb)
                    }
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> { done = true; cb.onError("कुछ सुनाई नहीं दिया") }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { done = true; cb.onError("माइक की परमिशन नहीं है") }
                    else -> { done = true; cb.onError("आवाज़ समझ नहीं आई (error $code)") }
                }
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        sr.startListening(intent)
    }

    private fun startVosk(cb: Callback) {
        Models.load(context, "model-hi", { model ->
            main.post {
                if (done) return@post
                try {
                    val rec = Recognizer(model, 16000f)
                    val svc = SpeechService(rec, 16000f)
                    vosk = svc
                    cb.onListening("vosk")
                    svc.startListening(object : org.vosk.android.RecognitionListener {
                        override fun onPartialResult(h: String) {
                            JSONObject(h).optString("partial").takeIf { it.isNotBlank() }?.let(cb::onPartial)
                        }
                        override fun onResult(h: String) = finish(JSONObject(h).optString("text"))
                        override fun onFinalResult(h: String) = finish(JSONObject(h).optString("text"))
                        override fun onError(e: Exception) {
                            if (!done) { done = true; main.post { cb.onError("माइक शुरू नहीं हुआ: ${e.message}") } }
                        }
                        override fun onTimeout() = finish(JSONObject(rec.finalResult).optString("text"))
                        private fun finish(text: String) {
                            if (done) return
                            if (text.isBlank()) return // keep listening until speech or timeout
                            done = true
                            main.post { stopVosk(); cb.onResult(text) }
                        }
                    }, 8000)
                    // Hard stop if nothing usable was heard
                    main.postDelayed({ if (!done) { done = true; stopVosk(); cb.onError("कुछ सुनाई नहीं दिया") } }, 9000)
                } catch (e: Exception) {
                    done = true
                    cb.onError("आवाज़ इंजन शुरू नहीं हुआ: ${e.message}")
                }
            }
        }, { e -> main.post { if (!done) { done = true; cb.onError(e.message ?: "voice model error") } } })
    }

    private fun stopAndroid() {
        android?.let { runCatching { it.cancel(); it.destroy() } }
        android = null
    }

    private fun stopVosk() {
        vosk?.let { runCatching { it.stop(); it.shutdown() } }
        vosk = null
    }

    fun stop() {
        done = true
        stopAndroid()
        stopVosk()
        main.removeCallbacksAndMessages(null)
    }
}
