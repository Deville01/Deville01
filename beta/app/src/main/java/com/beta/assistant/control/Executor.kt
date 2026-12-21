package com.beta.assistant.control

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.NotificationManager
import android.app.WallpaperManager
import android.bluetooth.BluetoothManager
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.view.KeyEvent
import com.beta.assistant.Prefs
import com.beta.assistant.core.Answers
import com.beta.assistant.core.Command
import com.beta.assistant.core.Command.Target
import com.beta.assistant.ui.MainActivity
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.random.Random

/** What Beta says back, what it does after speaking, and whether it is waiting for an answer. */
data class Reply(val text: String, val pending: Pending? = null, val after: (() -> Unit)? = null)

sealed class Pending {
    /** Several contacts matched: "kaun sa?" */
    data class Choose(val cmd: Command, val options: List<Contact>) : Pending()
    /** "Bhej doon?" before a message goes out. */
    data class Confirm(val cmd: Command, val to: Contact) : Pending()
}

/** Turns a [Command] into a real action on the phone. Everything here works without internet. */
class Executor(private val act: Activity) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = act.getSystemService(AudioManager::class.java)

    fun run(cmd: Command, done: (Reply) -> Unit) {
        try {
            exec(cmd, done)
        } catch (e: SecurityException) {
            done(Reply("इसके लिए परमिशन नहीं है। Beta ऐप खोलकर सेटअप पूरा कर दीजिए।", after = ::openSetup))
        } catch (e: Exception) {
            Prefs.log("exec ${cmd.javaClass.simpleName}: ${e.message}")
            done(Reply("माफ़ कीजिए, यह नहीं हो पाया।"))
        }
    }

    /** The user answered a question Beta asked. */
    fun answer(heard: String, p: Pending, done: (Reply) -> Unit) {
        when (p) {
            is Pending.Choose -> {
                val i = Answers.choice(heard)
                val pick = if (i != null && i in 1..p.options.size) p.options[i - 1]
                else Fuzzy.best(heard, p.options, { it.name }, 0.6).firstOrNull()?.first
                if (pick == null) {
                    if (Answers.yesNo(heard) == false) return done(Reply("ठीक है, रहने देते हैं।"))
                    return done(Reply("समझ नहीं आया। ${optionsText(p.options)}", p))
                }
                withContact(p.cmd, pick, done)
            }
            is Pending.Confirm -> when (Answers.yesNo(heard)) {
                true -> send(p.cmd, p.to, done)
                false -> done(Reply("ठीक है, नहीं भेजा।"))
                null -> done(Reply("भेज दूँ? हाँ या ना बोलिए।", p))
            }
        }
    }

    private fun exec(cmd: Command, done: (Reply) -> Unit) {
        when (cmd) {
            is Command.Call -> resolve(cmd, cmd.who, done)
            is Command.Sms -> resolve(cmd, cmd.who, done)
            is Command.WhatsApp -> resolve(cmd, cmd.who, done)
            is Command.Toggle -> toggle(cmd.target, cmd.on, done)
            is Command.Volume -> done(volume(cmd.action))
            is Command.Brightness -> done(brightness(cmd.action))
            is Command.OpenApp -> {
                val hit = Apps.launchIntent(act, cmd.name) ?: return done(Reply("\"${cmd.name}\" नाम का ऐप नहीं मिला।"))
                done(Reply("${hit.first} खोल रहा हूँ।") { act.startActivity(hit.second.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
            }
            is Command.Alarm -> {
                act.startActivity(Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, cmd.hour).putExtra(AlarmClock.EXTRA_MINUTES, cmd.minute)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, "Beta").putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                done(Reply("${spokenTime(cmd.hour, cmd.minute)} का अलार्म लगा दिया।"))
            }
            is Command.Timer -> {
                if (cmd.seconds <= 0) return done(Reply("कितने मिनट का? ऐसे बोलिए: दस मिनट का टाइमर लगाओ।"))
                act.startActivity(Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, cmd.seconds).putExtra(AlarmClock.EXTRA_MESSAGE, "Beta")
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                done(Reply("${spokenDuration(cmd.seconds)} का टाइमर शुरू।"))
            }
            is Command.Media -> {
                val key = when (cmd.action) {
                    Command.MediaAction.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
                    Command.MediaAction.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
                    Command.MediaAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
                    Command.MediaAction.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                }
                // Speak first, then press the key, so Beta's own voice doesn't get paused.
                done(Reply(if (cmd.action == Command.MediaAction.PAUSE) "रोक दिया।" else "ठीक है।") {
                    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
                    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
                })
            }
            is Command.Global -> BetaAccessibilityService.whenReady(act) { hands -> done(global(cmd.action, hands)) }
            Command.Wallpaper -> wallpaper(done)
            Command.ReadMessages -> done(readMessages())
            Command.Time -> {
                val c = Calendar.getInstance()
                done(Reply("अभी ${spokenTime(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))} हुए हैं।"))
            }
            Command.Date -> done(Reply("आज " + SimpleDateFormat("EEEE, d MMMM yyyy", Locale("hi", "IN")).format(Date()) + " है।"))
            Command.Battery -> {
                val bm = act.getSystemService(BatteryManager::class.java)
                val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                done(Reply("बैटरी $pct प्रतिशत है" + if (bm.isCharging) ", और चार्ज हो रही है।" else "।"))
            }
            Command.AnswerCall -> {
                val tm = act.getSystemService(TelecomManager::class.java)
                if (!granted(Manifest.permission.ANSWER_PHONE_CALLS)) return ask(Manifest.permission.ANSWER_PHONE_CALLS, done)
                @Suppress("DEPRECATION", "MissingPermission") tm.acceptRingingCall()
                done(Reply(""))
            }
            Command.EndCall -> {
                if (Build.VERSION.SDK_INT < 28) return done(Reply("इस फ़ोन पर कॉल काटना सपोर्ट नहीं है।"))
                if (!granted(Manifest.permission.ANSWER_PHONE_CALLS)) return ask(Manifest.permission.ANSWER_PHONE_CALLS, done)
                @Suppress("DEPRECATION", "MissingPermission") val ok = act.getSystemService(TelecomManager::class.java).endCall()
                done(Reply(if (ok) "कॉल काट दी।" else "अभी कोई कॉल नहीं चल रही।"))
            }
            Command.Help -> done(Reply("मैं कॉल, मैसेज, व्हाट्सऐप, वाईफाई, ब्लूटूथ, टॉर्च, आवाज़, ब्राइटनेस, अलार्म, टाइमर, वॉलपेपर, ऐप खोलना, और मैसेज पढ़कर सुनाना — सब बिना इंटरनेट कर सकता हूँ। जैसे बोलिए: राहुल को कॉल करो।"))
            Command.Cancel -> done(Reply("ठीक है।"))
            is Command.Unknown -> done(Reply("माफ़ कीजिए, यह समझ नहीं आया। \"क्या कर सकते हो\" पूछकर देखिए।"))
        }
    }

    // ------------------------------------------------------------------ people

    private fun resolve(cmd: Command, who: String, done: (Reply) -> Unit) {
        if (who.isBlank()) return done(Reply("किसको? नाम के साथ दोबारा बोलिए।"))
        if (!granted(Manifest.permission.READ_CONTACTS) && Contacts.find(act, who).isEmpty()) return ask(Manifest.permission.READ_CONTACTS, done)
        val found = Contacts.find(act, who)
        when {
            found.isEmpty() -> done(Reply("\"$who\" नाम का कोई कॉन्टैक्ट नहीं मिला।"))
            found.size == 1 -> withContact(cmd, found[0], done)
            else -> done(Reply(optionsText(found), Pending.Choose(cmd, found)))
        }
    }

    private fun optionsText(options: List<Contact>): String {
        val ord = listOf("पहला", "दूसरा", "तीसरा")
        return "कौन सा? " + options.mapIndexed { i, c -> "${ord[i]}, ${c.name}" }.joinToString("; ") + "।"
    }

    private fun withContact(cmd: Command, to: Contact, done: (Reply) -> Unit) {
        when (cmd) {
            is Command.Call -> {
                if (!granted(Manifest.permission.CALL_PHONE)) return ask(Manifest.permission.CALL_PHONE, done)
                done(Reply("${to.name} को कॉल कर रहा हूँ।") {
                    act.startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", to.number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                })
            }
            is Command.Sms, is Command.WhatsApp -> {
                val text = if (cmd is Command.Sms) cmd.text else (cmd as Command.WhatsApp).text
                if (text.isBlank()) return done(Reply("क्या लिखना है? \"${to.name} को मैसेज भेजो कि…\" ऐसे बोलिए।"))
                if (Prefs.confirmMessages) {
                    val where = if (cmd is Command.WhatsApp) "व्हाट्सऐप" else "मैसेज"
                    done(Reply("${to.name} को $where: \"$text\"। भेज दूँ?", Pending.Confirm(cmd, to)))
                } else send(cmd, to, done)
            }
            else -> done(Reply("ठीक है।"))
        }
    }

    private fun send(cmd: Command, to: Contact, done: (Reply) -> Unit) {
        if (cmd is Command.Sms) {
            if (!granted(Manifest.permission.SEND_SMS)) return ask(Manifest.permission.SEND_SMS, done)
            val sms = if (Build.VERSION.SDK_INT >= 31) act.getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
            val parts = sms.divideMessage(cmd.text)
            sms.sendMultipartTextMessage(to.number, null, parts, null, null)
            return done(Reply("${to.name} को मैसेज भेज दिया।"))
        }
        val text = (cmd as Command.WhatsApp).text
        val pkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { act.packageManager.getLaunchIntentForPackage(it) != null }
            ?: return done(Reply("इस फ़ोन में व्हाट्सऐप नहीं है।"))
        val url = "https://api.whatsapp.com/send?phone=${waNumber(to.number)}&text=" + URLEncoder.encode(text, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        BetaAccessibilityService.whenReady(act) { hands ->
            if (hands == null) {
                done(Reply("व्हाट्सऐप खोल रहा हूँ, भेजने का बटन आप दबा दीजिए।") { act.startActivity(intent) })
            } else {
                done(Reply("${to.name} को व्हाट्सऐप भेज रहा हूँ।") {
                    hands.armWhatsAppSend { ok -> if (!ok) Prefs.log("whatsapp: send button not found") }
                    act.startActivity(intent)
                })
            }
        }
    }

    /** WhatsApp wants the full international number without + or spaces. Indian 10-digit numbers get 91. */
    private fun waNumber(raw: String): String {
        var d = raw.filter { it.isDigit() }
        if (raw.trim().startsWith("00")) d = d.drop(2)
        if (d.length == 11 && d.startsWith("0")) d = d.drop(1)
        if (d.length == 10) d = "91$d"
        return d
    }

    // ------------------------------------------------------------------ toggles

    private fun toggle(t: Target, on: Boolean?, done: (Reply) -> Unit) {
        val name = targetName[t]!!
        fun said(state: Boolean?) = when (state) { true -> "$name चालू कर दिया।"; false -> "$name बंद कर दिया।"; null -> "$name बदल दिया।" }
        when (t) {
            Target.FLASHLIGHT -> {
                val cm = act.getSystemService(CameraManager::class.java)
                val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                    ?: return done(Reply("इस फ़ोन में टॉर्च नहीं मिली।"))
                val want = on ?: !torchOn
                cm.setTorchMode(id, want)
                torchOn = want
                return done(Reply(if (want) "टॉर्च जला दी।" else "टॉर्च बंद कर दी।"))
            }
            Target.DND -> {
                val nm = act.getSystemService(NotificationManager::class.java)
                if (!nm.isNotificationPolicyAccessGranted) {
                    return done(Reply("पहले Do Not Disturb की परमिशन दीजिए।") {
                        act.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                }
                val want = on ?: (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL)
                nm.setInterruptionFilter(if (want) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
                return done(Reply(if (want) "डू नॉट डिस्टर्ब चालू। अब फ़ोन परेशान नहीं करेगा।" else "डू नॉट डिस्टर्ब बंद।"))
            }
            Target.ROTATION -> {
                if (!Settings.System.canWrite(act)) return done(needWriteSettings())
                val cur = Settings.System.getInt(act.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                val want = on ?: !cur
                Settings.System.putInt(act.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (want) 1 else 0)
                return done(Reply(said(want)))
            }
            Target.WIFI -> if (Build.VERSION.SDK_INT < 29) {
                @Suppress("DEPRECATION") val wm = act.applicationContext.getSystemService(WifiManager::class.java)
                @Suppress("DEPRECATION") val want = on ?: !wm.isWifiEnabled
                @Suppress("DEPRECATION") wm.isWifiEnabled = want
                return done(Reply(said(want)))
            }
            Target.BLUETOOTH -> if (Build.VERSION.SDK_INT < 33) {
                val bt = act.getSystemService(BluetoothManager::class.java)?.adapter ?: return done(Reply("ब्लूटूथ नहीं मिला।"))
                if (Build.VERSION.SDK_INT >= 31 && !granted(Manifest.permission.BLUETOOTH_CONNECT)) return ask(Manifest.permission.BLUETOOTH_CONNECT, done)
                val want = on ?: !bt.isEnabled
                @Suppress("DEPRECATION", "MissingPermission") if (want) bt.enable() else bt.disable()
                return done(Reply(said(want)))
            }
            else -> {}
        }
        // Wi-Fi, Bluetooth (new Android), mobile data, hotspot, airplane, location → tap the Quick Settings tile.
        BetaAccessibilityService.whenReady(act) { hands ->
            if (hands == null) done(Reply("$name के लिए Beta को \"Accessibility\" की परमिशन चाहिए। सेटअप खोल रहा हूँ।", after = ::openSetup))
            else tapTile(hands, t, on, name, ::said, done)
        }
    }

    private fun tapTile(hands: BetaAccessibilityService, t: Target, on: Boolean?, name: String, said: (Boolean?) -> String, done: (Reply) -> Unit) {
        hands.toggleTile(t, on) { result, state ->
            main.post {
                when (result) {
                    BetaAccessibilityService.Result.DONE -> done(Reply(said(state)))
                    BetaAccessibilityService.Result.ALREADY -> done(Reply(if (state == true) "$name पहले से चालू है।" else "$name पहले से बंद है।"))
                    BetaAccessibilityService.Result.NOT_FOUND -> done(Reply("$name का बटन नहीं मिला, सेटिंग खोल रहा हूँ।") { openPanel(t) })
                    BetaAccessibilityService.Result.UNSURE -> done(Reply("$name का बटन दबा दिया है, एक बार देख लीजिए।"))
                }
            }
        }
    }

    private fun openPanel(t: Target) {
        val action = when (t) {
            Target.WIFI -> if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            Target.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            Target.MOBILE_DATA -> if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_DATA_ROAMING_SETTINGS
            Target.AIRPLANE -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            Target.LOCATION -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            Target.HOTSPOT -> Settings.ACTION_WIRELESS_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        act.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ------------------------------------------------------------------ sound & screen

    private fun volume(l: Command.Level): Reply {
        val s = AudioManager.STREAM_MUSIC
        val max = audio.getStreamMaxVolume(s)
        val flags = AudioManager.FLAG_SHOW_UI
        when (l) {
            Command.Level.Up -> repeat(2) { audio.adjustStreamVolume(s, AudioManager.ADJUST_RAISE, flags) }
            Command.Level.Down -> repeat(2) { audio.adjustStreamVolume(s, AudioManager.ADJUST_LOWER, flags) }
            Command.Level.Max -> audio.setStreamVolume(s, max, flags)
            Command.Level.Mute -> {
                audio.adjustStreamVolume(s, AudioManager.ADJUST_MUTE, flags)
                return Reply("") // silent on purpose
            }
            is Command.Level.Percent -> audio.setStreamVolume(s, (max * l.value.coerceIn(0, 100) / 100.0).toInt(), flags)
        }
        if (l != Command.Level.Mute) audio.adjustStreamVolume(s, AudioManager.ADJUST_UNMUTE, 0)
        val pct = audio.getStreamVolume(s) * 100 / max
        return Reply("आवाज़ $pct प्रतिशत।")
    }

    private fun brightness(l: Command.Level): Reply {
        if (!Settings.System.canWrite(act)) return needWriteSettings()
        val cr = act.contentResolver
        val cur = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        val next = when (l) {
            Command.Level.Up -> cur + 64
            Command.Level.Down -> cur - 64
            Command.Level.Max -> 255
            Command.Level.Mute -> 10
            is Command.Level.Percent -> 255 * l.value / 100
        }.coerceIn(5, 255)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, next)
        act.window.attributes = act.window.attributes.apply { screenBrightness = next / 255f }
        return Reply("ब्राइटनेस ${next * 100 / 255} प्रतिशत।")
    }

    private fun needWriteSettings() = Reply("इसके लिए \"सिस्टम सेटिंग बदलने\" की परमिशन चाहिए।") {
        act.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${act.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun global(a: Command.GlobalAction, hands: BetaAccessibilityService?): Reply {
        if (a == Command.GlobalAction.HOME && hands == null) {
            return Reply("") { act.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        if (hands == null) return Reply("इसके लिए Beta को \"Accessibility\" की परमिशन चाहिए।", after = ::openSetup)
        val code = when (a) {
            Command.GlobalAction.HOME -> AccessibilityService.GLOBAL_ACTION_HOME
            Command.GlobalAction.BACK -> AccessibilityService.GLOBAL_ACTION_BACK
            Command.GlobalAction.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
            Command.GlobalAction.NOTIFICATIONS -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            Command.GlobalAction.QUICK_SETTINGS -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            Command.GlobalAction.LOCK -> if (Build.VERSION.SDK_INT >= 28) AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN else return Reply("इस फ़ोन पर लॉक सपोर्ट नहीं है।")
            Command.GlobalAction.SCREENSHOT -> if (Build.VERSION.SDK_INT >= 28) AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT else return Reply("इस फ़ोन पर स्क्रीनशॉट सपोर्ट नहीं है।")
        }
        // Close Beta's panel first so the screenshot / lock / home happens on what's behind it.
        return Reply("") {
            act.finish()
            main.postDelayed({ hands.global(code) }, if (a == Command.GlobalAction.SCREENSHOT) 700 else 250)
        }
    }

    // ------------------------------------------------------------------ wallpaper

    private fun wallpaper(done: (Reply) -> Unit) {
        val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        val usePhotos = granted(perm)
        thread {
            val ok = runCatching {
                val dm = act.resources.displayMetrics
                val w = dm.widthPixels; val h = dm.heightPixels
                val bmp = (if (usePhotos) randomPhoto(w, h) else null) ?: gradient(w, h)
                WallpaperManager.getInstance(act).setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
            }.onFailure { Prefs.log("wallpaper: ${it.message}") }.isSuccess
            main.post {
                done(Reply(when {
                    !ok -> "वॉलपेपर नहीं बदल पाया।"
                    usePhotos -> "आपकी गैलरी की एक फ़ोटो से वॉलपेपर बदल दिया।"
                    else -> "नया वॉलपेपर लगा दिया। गैलरी की फ़ोटो लगवानी हो तो फ़ोटो की परमिशन दीजिए।"
                }))
            }
        }
    }

    private fun randomPhoto(w: Int, h: Int): Bitmap? {
        val ids = mutableListOf<Long>()
        act.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.WIDTH, MediaStore.Images.Media.HEIGHT),
            null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { c ->
            while (c.moveToNext() && ids.size < 400) {
                // Skip screenshots-sized tiny images; prefer real photos
                if (c.getInt(1) >= 720 || c.getInt(2) >= 720) ids += c.getLong(0)
            }
        }
        if (ids.isEmpty()) return null
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ids[Random.nextInt(ids.size)])
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        act.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) sample *= 2
        val src = act.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        // Centre-crop to the screen shape
        val scale = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val cw = (w / scale).toInt().coerceAtMost(src.width); val ch = (h / scale).toInt().coerceAtMost(src.height)
        val crop = Bitmap.createBitmap(src, (src.width - cw) / 2, (src.height - ch) / 2, cw, ch)
        return Bitmap.createScaledBitmap(crop, w, h, true)
    }

    private fun gradient(w: Int, h: Int): Bitmap {
        val hue = Random.nextFloat() * 360f
        val a = android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.65f, 0.55f))
        val b = android.graphics.Color.HSVToColor(floatArrayOf((hue + 50f) % 360f, 0.8f, 0.18f))
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w * 0.4f, h.toFloat(), a, b, Shader.TileMode.CLAMP) })
        return bmp
    }

    // ------------------------------------------------------------------ messages

    private fun readMessages(): Reply {
        if (!MessageListenerService.connected) {
            return Reply("मैसेज पढ़ने के लिए Beta को \"Notification access\" चाहिए। सेटिंग खोल रहा हूँ।") {
                act.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        val msgs = MessageListenerService.unread(5)
        if (msgs.isEmpty()) return Reply("कोई नया मैसेज नहीं है।")
        val text = msgs.joinToString(" ") { "${it.app} पर ${it.from}: ${it.text.take(160)}।" }
        MessageListenerService.clear()
        return Reply((if (msgs.size == 1) "एक नया मैसेज है। " else "${msgs.size} नए मैसेज हैं। ") + text)
    }

    // ------------------------------------------------------------------ helpers

    private fun granted(p: String) = act.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun ask(p: String, done: (Reply) -> Unit) {
        act.requestPermissions(arrayOf(p), 1)
        done(Reply("परमिशन दे दीजिए, फिर दोबारा बोलिए।"))
    }

    private fun openSetup() {
        act.startActivity(Intent(act, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun spokenTime(h: Int, m: Int): String {
        val part = when (h) { in 4..11 -> "सुबह"; in 12..15 -> "दोपहर"; in 16..19 -> "शाम"; else -> "रात" }
        val h12 = if (h % 12 == 0) 12 else h % 12
        return if (m == 0) "$part $h12 बजे" else "$part $h12 बजकर $m मिनट"
    }

    private fun spokenDuration(sec: Int): String {
        val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
        return listOfNotNull(h.takeIf { it > 0 }?.let { "$it घंटे" }, m.takeIf { it > 0 }?.let { "$it मिनट" }, s.takeIf { it > 0 }?.let { "$it सेकंड" }).joinToString(" ")
    }

    companion object {
        private var torchOn = false
        val targetName = mapOf(
            Target.WIFI to "वाईफाई", Target.BLUETOOTH to "ब्लूटूथ", Target.MOBILE_DATA to "मोबाइल डेटा", Target.HOTSPOT to "हॉटस्पॉट",
            Target.AIRPLANE to "एयरप्लेन मोड", Target.LOCATION to "लोकेशन", Target.FLASHLIGHT to "टॉर्च", Target.DND to "डू नॉट डिस्टर्ब",
            Target.ROTATION to "ऑटो रोटेट",
        )
    }
}
