package com.beta.assistant.assistant

import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/** Required by Android for a default assistant. Beta does its listening itself, so this just declines. */
class BetaRecognitionService : RecognitionService() {
    override fun onStartListening(intent: Intent?, cb: Callback) {
        runCatching { cb.error(SpeechRecognizer.ERROR_CLIENT) }
    }
    override fun onCancel(cb: Callback) {}
    override fun onStopListening(cb: Callback) {}
}
