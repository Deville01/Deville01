package com.beta.assistant.control

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

data class Msg(val app: String, val from: String, val text: String, val time: Long)

/** Keeps the last few incoming messages (WhatsApp, SMS, Telegram…) so Beta can read them out. Nothing leaves the phone. */
class MessageListenerService : NotificationListenerService() {
    override fun onListenerConnected() { connected = true }
    override fun onListenerDisconnected() { connected = false }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val app = appNames[sbn.packageName] ?: return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras
        val from = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: return
        if (text.isBlank() || Regex("^\\d+ (new )?messages?").containsMatchIn(text)) return
        synchronized(recent) {
            recent.removeAll { it.from == from && it.text == text }
            recent.add(0, Msg(app, from, text, sbn.postTime))
            while (recent.size > 20) recent.removeAt(recent.size - 1)
        }
    }

    companion object {
        @Volatile var connected = false
        val recent = mutableListOf<Msg>()

        private val appNames = mapOf(
            "com.whatsapp" to "WhatsApp", "com.whatsapp.w4b" to "WhatsApp Business",
            "com.google.android.apps.messaging" to "SMS", "com.samsung.android.messaging" to "SMS",
            "com.android.mms" to "SMS", "com.android.messaging" to "SMS", "com.miui.mms" to "SMS",
            "org.telegram.messenger" to "Telegram", "com.instagram.android" to "Instagram",
        )

        fun unread(max: Int = 5): List<Msg> = synchronized(recent) { recent.take(max) }
        fun clear() = synchronized(recent) { recent.clear() }
    }
}
