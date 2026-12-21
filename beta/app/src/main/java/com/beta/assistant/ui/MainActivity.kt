package com.beta.assistant.ui

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import com.beta.assistant.Prefs
import com.beta.assistant.R
import com.beta.assistant.control.BetaAccessibilityService
import com.beta.assistant.control.MessageListenerService
import com.beta.assistant.voice.WakeWordService

/** Setup checklist: each permission Beta needs, with a ✅ / button, plus the "Hey Beta" switch. */
class MainActivity : Activity() {
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(28), dp(20), dp(40)) }
        scroll.addView(list)
        setContentView(scroll)
        if (intent.getBooleanExtra(EXTRA_START_WAKE, false)) WakeWordService.start(this)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun render() {
        list.removeAllViews()
        text("Beta", 34f, "#FFFFFF", bold = true)
        text("आपका ऑफ़लाइन वॉइस असिस्टेंट — बिना इंटरनेट।", 15f, "#9A9AB0")

        val talk = Button(this).apply {
            text = "🎤  Beta से बात करें"
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.mic_bg)
            setOnClickListener { startActivity(Intent(this@MainActivity, AssistActivity::class.java)) }
        }
        list.addView(talk, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(60)).apply { topMargin = dp(20); bottomMargin = dp(8) })

        header("सेटअप (एक बार)")
        val basic = buildList {
            add(Manifest.permission.RECORD_AUDIO); add(Manifest.permission.READ_CONTACTS); add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.SEND_SMS); add(Manifest.permission.ANSWER_PHONE_CALLS); add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        step("1. माइक, कॉन्टैक्ट, कॉल, SMS", "बोलकर कॉल और मैसेज करने के लिए", basic.all(::granted)) {
            requestPermissions(basic.toTypedArray(), 1)
        }
        val photos = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        step("2. फ़ोटो", "गैलरी की फ़ोटो से वॉलपेपर बदलने के लिए", granted(photos)) { requestPermissions(arrayOf(photos), 2) }
        step("3. Accessibility (ज़रूरी)", "वाईफाई, ब्लूटूथ, डेटा, हॉटस्पॉट, लॉक, स्क्रीनशॉट, व्हाट्सऐप भेजना।\nसेटिंग में \"Beta\" ढूंढकर चालू करें। अगर बटन धूसर (grey) है: App info → ⋮ → \"Allow restricted settings\" दबाएँ।",
            accessibilityOn()) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        step("4. Notification access", "आए हुए मैसेज पढ़कर सुनाने के लिए", notificationAccessOn() || MessageListenerService.connected) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        step("5. सिस्टम सेटिंग बदलना", "ब्राइटनेस और ऑटो-रोटेट के लिए", Settings.System.canWrite(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        }
        step("6. Do Not Disturb", "\"साइलेंट कर दो / DND चालू करो\" के लिए", getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
        step("7. पावर बटन से Beta", "Default digital assistant app → Beta चुनें। फिर पावर बटन दबाकर रखें (या होम बटन)।", isDefaultAssistant()) {
            val i = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
            startActivity(if (i.resolveActivity(packageManager) != null) i else Intent(Settings.ACTION_SETTINGS))
        }
        val pm = getSystemService(PowerManager::class.java)
        step("8. बैटरी से न रोके", "ताकि \"Hey Beta\" बंद न हो। Xiaomi/Vivo/Oppo पर Autostart भी चालू करें।", pm.isIgnoringBatteryOptimizations(packageName)) {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }

        header("\"Hey Beta\"")
        val sw = Switch(this).apply {
            text = "\"Hey Beta\" बोलकर जगाएँ"
            textSize = 17f
            setTextColor(Color.WHITE)
            isChecked = Prefs.wakeWord
            setOnCheckedChangeListener { _, on ->
                Prefs.wakeWord = on
                if (on) {
                    if (!granted(Manifest.permission.RECORD_AUDIO)) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 3)
                    WakeWordService.start(this@MainActivity)
                } else WakeWordService.stop(this@MainActivity)
            }
        }
        list.addView(sw)
        text("हमेशा सुनता है, पर सब कुछ फ़ोन के अंदर — कोई आवाज़ बाहर नहीं जाती। बैटरी थोड़ी ज़्यादा लगती है।", 13f, "#9A9AB0")

        header("आवाज़ पहचान")
        val onDevice = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        text(if (onDevice) "✅ फ़ोन का अपना ऑफ़लाइन इंजन मिला (सबसे अच्छी हिंदी)। न चले तो Beta अपना इंजन इस्तेमाल करेगा।"
             else "Beta का अपना ऑफ़लाइन हिंदी इंजन इस्तेमाल होगा।\nबेहतर पहचान के लिए: Settings → Google → Voice → Offline speech recognition → हिंदी डाउनलोड करें (एक बार नेट चाहिए)।", 14f, "#D7CCFF")
        val vosk = Switch(this).apply {
            text = "हमेशा Beta का अपना इंजन इस्तेमाल करें"
            setTextColor(Color.WHITE)
            isChecked = Prefs.engine == "vosk"
            setOnCheckedChangeListener { _, on -> Prefs.engine = if (on) "vosk" else "auto" }
        }
        list.addView(vosk)
        val confirm = Switch(this).apply {
            text = "मैसेज भेजने से पहले पूछें"
            setTextColor(Color.WHITE)
            isChecked = Prefs.confirmMessages
            setOnCheckedChangeListener { _, on -> Prefs.confirmMessages = on }
        }
        list.addView(confirm)

        header("ऐसे बोलिए")
        text(EXAMPLES, 15f, "#FFFFFF")

        header("लॉग")
        text(Prefs.lastLog.lines().takeLast(25).joinToString("\n").ifBlank { "—" }, 12f, "#77778A")
    }

    private fun accessibilityOn(): Boolean {
        if (BetaAccessibilityService.instance != null) return true
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return on.contains(ComponentName(this, BetaAccessibilityService::class.java).flattenToString())
    }

    private fun notificationAccessOn(): Boolean {
        val on = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return on.contains(packageName)
    }

    private fun isDefaultAssistant(): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) return rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)
        }
        val cur = Settings.Secure.getString(contentResolver, "voice_interaction_service") ?: return false
        return cur.startsWith(packageName)
    }

    private fun header(s: String) = text(s, 13f, "#B39DFF", bold = true, top = 26)

    private fun text(s: String, size: Float, color: String, bold: Boolean = false, top: Int = 4) {
        list.addView(TextView(this).apply {
            text = s; textSize = size; setTextColor(Color.parseColor(color))
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(top), 0, dp(4))
        })
    }

    private fun step(title: String, why: String, done: Boolean, action: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.card_bg)
            setPadding(dp(16), dp(12), dp(12), dp(12))
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply { text = title; textSize = 16f; setTextColor(Color.WHITE) })
        col.addView(TextView(this).apply { text = why; textSize = 13f; setTextColor(Color.parseColor("#9A9AB0")) })
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (done) row.addView(TextView(this).apply { text = "✅"; textSize = 20f })
        else row.addView(Button(this).apply { text = "चालू करें"; setOnClickListener { action() } })
        list.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        if (code == 3 && Prefs.wakeWord) WakeWordService.start(this)
        render()
    }

    companion object {
        const val EXTRA_START_WAKE = "start_wake"
        private val EXAMPLES = """
            • राहुल को कॉल करो
            • मम्मी को मैसेज भेजो कि मैं आ रहा हूँ
            • Amit ko WhatsApp karo ki meeting 5 baje hai
            • वाईफाई बंद करो  •  ब्लूटूथ चालू करो
            • टॉर्च जलाओ  •  आवाज़ बढ़ाओ  •  ब्राइटनेस 50
            • सुबह 6 बजे का अलार्म लगाओ  •  10 मिनट का टाइमर
            • वॉलपेपर बदलो  •  YouTube खोलो
            • मेरे मैसेज पढ़ो  •  बैटरी कितनी है
            • फ़ोन लॉक करो  •  स्क्रीनशॉट लो
            • कॉल उठाओ  •  कॉल काटो
        """.trimIndent()
    }
}
