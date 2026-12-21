package com.beta.assistant.voice

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.beta.assistant.BetaApp
import com.beta.assistant.Prefs
import com.beta.assistant.R
import com.beta.assistant.ui.MainActivity

/** Restarts "Hey Beta" after a reboot or app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED && i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!Prefs.wakeWord) return
        if (Build.VERSION.SDK_INT < 34) {
            WakeWordService.start(c)
            return
        }
        // Android 14+ forbids starting the microphone from boot. One tap brings it back.
        val pi = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_START_WAKE, true), PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(NotificationManager::class.java).notify(8,
            Notification.Builder(c, BetaApp.CH_ALERT)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle("\"Hey Beta\" चालू करें")
                .setContentText("फ़ोन रीस्टार्ट हुआ है — एक बार टैप करें")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build())
    }
}
