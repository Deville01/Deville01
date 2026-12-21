package com.beta.assistant.control

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.beta.assistant.Prefs
import com.beta.assistant.core.Command.Target

/**
 * Beta's "hands". Android doesn't let normal apps switch Wi-Fi / Bluetooth / data / hotspot any more,
 * so Beta does what you would do: pull down Quick Settings and tap the tile.
 * Also: home/back/lock/screenshot, and tapping WhatsApp's send button.
 */
class BetaAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var whatsAppSendUntil = 0L
    private var onWhatsAppSent: ((Boolean) -> Unit)? = null

    override fun onServiceConnected() {
        instance = this
        Prefs.log("accessibility: connected")
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (System.currentTimeMillis() < whatsAppSendUntil && (pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b")) {
            val root = rootInActiveWindow ?: return
            val btn = root.findAccessibilityNodeInfosByViewId("$pkg:id/send").firstOrNull()
                ?: findByText(root, listOf("Send", "भेजें"))?.takeIf { it.isClickable }
            if (btn != null && btn.isEnabled) {
                whatsAppSendUntil = 0
                btn.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                main.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, 700)
                onWhatsAppSent?.invoke(true)
                onWhatsAppSent = null
            }
        }
    }

    /** Called right before opening a WhatsApp chat with the text pre-filled. */
    fun armWhatsAppSend(done: (Boolean) -> Unit) {
        whatsAppSendUntil = System.currentTimeMillis() + 8000
        onWhatsAppSent = done
        main.postDelayed({
            if (whatsAppSendUntil != 0L) { whatsAppSendUntil = 0; onWhatsAppSent?.invoke(false); onWhatsAppSent = null }
        }, 8200)
    }

    fun global(action: Int): Boolean = performGlobalAction(action)

    // ------------------------------------------------------------------ Quick Settings toggles

    enum class Result { DONE, ALREADY, NOT_FOUND, UNSURE }

    /**
     * Finds the tile for [target] in Quick Settings and sets it to [wantOn] (null = flip).
     * Pixel / Android 12+ phones have no Wi-Fi or Mobile-data tile, only "Internet", which opens a popup
     * with a Mobile data switch and a Wi-Fi switch, so for those Beta opens the popup and picks the right one.
     */
    fun toggleTile(target: Target, wantOn: Boolean?, done: (Result, Boolean?) -> Unit) {
        val labels = tileLabels[target] ?: return done(Result.NOT_FOUND, null)
        val opened = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        Prefs.log("qs: open requested=$opened")
        // Wait until the Quick Settings panel is really open (checks every 0.4 s, up to 6 s)
        fun waitOpen(left: Int) {
            val open = pager() != null || roots().any { r -> findAll(r) { it.isCheckable }.size >= 3 }
            if (!open && left > 0) { main.postDelayed({ waitOpen(left - 1) }, 400); return }
            main.postDelayed({ toFirstPage(0) { searchPages(target, labels, wantOn, page = 0, useInternet = false, done) } }, 300)
        }
        main.postDelayed({ waitOpen(15) }, 400)
    }

    private fun roots() = windows.mapNotNull { it.root } + listOfNotNull(rootInActiveWindow)
    private fun pager() = roots().firstNotNullOfOrNull { findScrollable(it) }

    /** Quick Settings remembers its last page: swipe back to page 1 first. */
    private fun toFirstPage(tries: Int, then: () -> Unit) {
        val p = pager()
        if (tries < 4 && p != null && p.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) main.postDelayed({ toFirstPage(tries + 1, then) }, 450)
        else then()
    }

    private fun searchPages(target: Target, labels: List<String>, wantOn: Boolean?, page: Int, useInternet: Boolean, done: (Result, Boolean?) -> Unit) {
        val wanted = if (useInternet) internetLabels else labels
        val tile = roots().firstNotNullOfOrNull { findTileNode(it, wanted) }
        Prefs.log("qs: page $page, ${roots().size} windows, pager=${pager() != null}, ${if (useInternet) "internet " else ""}tile=${tile?.let { textOf(it).take(40) }}")
        if (tile != null) {
            if (useInternet) return useInternetDialog(tile, target, wantOn, done)
            return tapTile(tile, wantOn, done)
        }
        if (page < 3 && pager()?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true) {
            main.postDelayed({ searchPages(target, labels, wantOn, page + 1, useInternet, done) }, 500)
            return
        }
        // Own tile nowhere → Wi-Fi / mobile data may live inside the "Internet" tile
        if (!useInternet && (target == Target.WIFI || target == Target.MOBILE_DATA)) {
            toFirstPage(0) { searchPages(target, labels, wantOn, 0, useInternet = true, done) }
            return
        }
        closeShade()
        done(Result.NOT_FOUND, null)
    }

    private fun tapTile(tile: AccessibilityNodeInfo, wantOn: Boolean?, done: (Result, Boolean?) -> Unit) {
        val isOn = stateOf(tile)
        if (wantOn != null && isOn == wantOn) {
            closeShade()
            return done(Result.ALREADY, isOn)
        }
        val target = clickable(tile)
        target?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        // Bluetooth / hotspot take a moment to switch: re-check every 0.5 s for up to 3 s.
        fun check(left: Int) {
            val after = target?.let { runCatching { it.refresh(); stateOf(it) }.getOrNull() }
            val changed = after != null && isOn != null && after != isOn
            if (!changed && after != null && isOn != null && left > 0) { main.postDelayed({ check(left - 1) }, 500); return }
            closeShade()
            when {
                changed || isOn == null || after == null -> done(Result.DONE, after ?: wantOn ?: isOn?.not())
                else -> done(Result.UNSURE, after) // tapped, but the tile still shows the old state
            }
        }
        main.postDelayed({ check(6) }, 600)
    }

    private fun useInternetDialog(tile: AccessibilityNodeInfo, target: Target, wantOn: Boolean?, done: (Result, Boolean?) -> Unit) {
        clickable(tile)?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val id = if (target == Target.WIFI) "wifi_toggle" else "mobile_toggle"
        val names = tileLabels[target]!!.map(::norm)
        fun findSwitch() = roots().firstNotNullOfOrNull { r ->
            findAll(r) { n -> n.isCheckable && (n.viewIdResourceName?.endsWith(":id/$id") == true || names.any { norm(textOf(n)).startsWith(it) }) }.firstOrNull()
        }
        // The popup can take a moment to appear: look every 0.5 s for up to 6 s.
        fun attempt(left: Int) {
            val sw = findSwitch()
            if (sw == null && left > 0) { main.postDelayed({ attempt(left - 1) }, 500); return }
            Prefs.log("qs: internet popup switch=${sw?.viewIdResourceName} checked=${sw?.isChecked}")
            if (sw == null) {
                performGlobalAction(GLOBAL_ACTION_BACK); closeShade()
                return done(Result.NOT_FOUND, null)
            }
            val isOn = sw.isChecked
            val result = if (wantOn != null && isOn == wantOn) Result.ALREADY else {
                clickable(sw)?.performAction(AccessibilityNodeInfo.ACTION_CLICK); Result.DONE
            }
            // Turning mobile data off asks "Turn off mobile data?": press the confirm button if it shows up.
            if (result == Result.DONE) main.postDelayed({ confirmDialog(4) }, 500)
            main.postDelayed({
                val after = runCatching { sw.refresh(); sw.isChecked }.getOrNull()
                roots().firstNotNullOfOrNull { r -> r.findAccessibilityNodeInfosByViewId("com.android.systemui:id/done_button").firstOrNull() }
                    ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: performGlobalAction(GLOBAL_ACTION_BACK)
                closeShade()
                when {
                    result == Result.ALREADY -> done(result, isOn)
                    after != null && after == isOn -> done(Result.UNSURE, isOn) // tapped, but no change seen
                    else -> done(Result.DONE, after ?: wantOn ?: !isOn)
                }
            }, 3000)
        }
        main.postDelayed({ attempt(12) }, 500)
    }

    private val confirmWords = listOf("turn off", "ok", "बंद करें", "बंद करे", "ठीक है", "continue", "जारी रखें")

    private fun confirmDialog(left: Int) {
        val btn = roots().firstNotNullOfOrNull { r ->
            findAll(r) { n -> n.isClickable && n.className?.contains("Button") == true && norm(n.text?.toString() ?: "") in confirmWords }.firstOrNull()
        }
        if (btn != null) { Prefs.log("qs: confirmed \"${btn.text}\""); btn.performAction(AccessibilityNodeInfo.ACTION_CLICK); return }
        if (left > 0) main.postDelayed({ confirmDialog(left - 1) }, 400)
    }

    private fun closeShade() {
        main.postDelayed({
            if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            else performGlobalAction(GLOBAL_ACTION_BACK)
        }, 300)
    }

    private fun textOf(n: AccessibilityNodeInfo): String = buildString {
        append(n.text ?: ""); append(' '); append(n.contentDescription ?: "")
        if (Build.VERSION.SDK_INT >= 30) { append(' '); append(n.stateDescription ?: "") }
    }.lowercase()

    /** Lower-case, and the fancy hyphens Android uses in "Wi‑Fi" become a normal one. */
    private fun norm(s: String) = s.lowercase().replace('\u2011', '-').replace('\u2010', '-').replace('\u2013', '-').trim()

    /**
     * A tile's title comes first in its text ("Bluetooth, Off") or is its whole description ("Bluetooth.").
     * Only match at the start: "Screen Cast, Wi-Fi not connected" must NOT count as the Wi-Fi tile.
     */
    private fun findTileNode(root: AccessibilityNodeInfo, labels: List<String>): AccessibilityNodeInfo? {
        val lower = labels.map(::norm)
        fun titleMatch(raw: CharSequence?): Boolean {
            val t = norm(raw?.toString() ?: return false)
            return lower.any { l -> t == l || t.startsWith("$l,") || t.startsWith("$l.") }
        }
        // Must be the tappable tile itself, not a caption inside another tile ("Screen Cast: Wi-Fi not connected")
        return findAll(root) { n ->
            (n.isClickable || n.isCheckable) && (titleMatch(n.text) || titleMatch(n.contentDescription)) && !norm(textOf(n)).contains("saver")
        }.sortedBy { if (it.isCheckable) 0 else 1 }.firstOrNull()
    }

    /** On/off from the tile's checked state or its description ("Wi-Fi, On" / "Bluetooth. Off"). */
    private fun stateOf(n: AccessibilityNodeInfo): Boolean? {
        val node = clickable(n) ?: n
        if (node.isCheckable) return node.isChecked
        val t = textOf(node) + " " + textOf(n)
        val on = Regex("\\b(on|चालू|ऑन)\\b").containsMatchIn(t) || t.contains("connected")
        val off = Regex("\\b(off|बंद|ऑफ)\\b").containsMatchIn(t) || t.contains("unavailable")
        return when { on && !off -> true; off && !on -> false; else -> null }
    }

    private fun clickable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = n
        var depth = 0
        while (cur != null && depth < 4) {
            if (cur.isClickable) return cur
            cur = cur.parent; depth++
        }
        return null
    }

    private fun findScrollable(root: AccessibilityNodeInfo) = findAll(root) { it.isScrollable }.firstOrNull()

    private fun findByText(root: AccessibilityNodeInfo, labels: List<String>) =
        findAll(root) { n -> labels.any { textOf(n).contains(it.lowercase()) } }.firstOrNull()

    private fun findAll(root: AccessibilityNodeInfo, pred: (AccessibilityNodeInfo) -> Boolean): List<AccessibilityNodeInfo> {
        val out = mutableListOf<AccessibilityNodeInfo>()
        val stack = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        var seen = 0
        while (stack.isNotEmpty() && seen < 3000) {
            val n = stack.removeLast(); seen++
            if (pred(n)) out += n
            for (i in n.childCount - 1 downTo 0) n.getChild(i)?.let(stack::add)
        }
        return out
    }

    companion object {
        @Volatile var instance: BetaAccessibilityService? = null

        /** Is Beta switched on in Settings → Accessibility (even if Android hasn't attached it yet)? */
        fun isEnabled(c: android.content.Context): Boolean {
            val on = android.provider.Settings.Secure.getString(c.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return on.contains("${c.packageName}/") && on.contains("BetaAccessibilityService")
        }

        /**
         * After the app was asleep, Android re-attaches the service a moment after Beta's screen opens.
         * If it's enabled, wait up to 4 s for it instead of wrongly saying "permission chahiye".
         */
        fun whenReady(c: android.content.Context, cb: (BetaAccessibilityService?) -> Unit) {
            instance?.let { return cb(it) }
            if (!isEnabled(c)) return cb(null)
            val h = Handler(Looper.getMainLooper())
            var left = 20
            fun poll() {
                val s = instance
                if (s != null || --left <= 0) cb(s) else h.postDelayed(::poll, 200)
            }
            h.postDelayed(::poll, 200)
        }

        /** Tile names across Pixel, Samsung (One UI), Xiaomi (HyperOS/MIUI), Oppo/Realme/Vivo, in English & Hindi UI. */
        val internetLabels = listOf("Internet", "इंटरनेट")

        val tileLabels = mapOf(
            Target.WIFI to listOf("Wi-Fi", "WiFi", "WLAN", "वाई-फ़ाई", "वाई-फाई", "वाईफ़ाई", "वाईफाई"),
            Target.BLUETOOTH to listOf("Bluetooth", "ब्लूटूथ"),
            Target.MOBILE_DATA to listOf("Mobile data", "Cellular data", "Data", "मोबाइल डेटा", "मोबाइल डाटा", "डेटा"),
            Target.HOTSPOT to listOf("Hotspot", "Mobile Hotspot", "Personal hotspot", "हॉटस्पॉट"),
            Target.AIRPLANE to listOf("Airplane mode", "Aeroplane mode", "Flight mode", "Airplane", "हवाई जहाज़ मोड", "हवाई जहाज मोड", "फ़्लाइट मोड"),
            Target.LOCATION to listOf("Location", "GPS", "जगह की जानकारी", "लोकेशन", "स्थान"),
        )
    }
}
