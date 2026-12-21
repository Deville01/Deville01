package com.beta.assistant

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.beta.assistant.voice.Speaker

class BetaApp : Application() {
    lateinit var speaker: Speaker
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        Prefs.init(this)
        speaker = Speaker(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_LISTEN, "Hey Beta listening", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_ALERT, "Beta alerts", NotificationManager.IMPORTANCE_HIGH))
    }

    companion object {
        const val CH_LISTEN = "listen"
        const val CH_ALERT = "alert"
        lateinit var instance: BetaApp
            private set
    }
}
