package com.beta.assistant.control

import android.content.Context
import android.content.Intent

data class App(val label: String, val pkg: String)

object Apps {
    /** Common spoken names → package, so "insta", "yt", "phonepe" work even if the label differs. */
    private val aliases = mapOf(
        "insta" to "com.instagram.android", "instagram" to "com.instagram.android", "इंस्टा" to "com.instagram.android", "इंस्टाग्राम" to "com.instagram.android",
        "yt" to "com.google.android.youtube", "youtube" to "com.google.android.youtube", "यूट्यूब" to "com.google.android.youtube",
        "whatsapp" to "com.whatsapp", "व्हाट्सएप" to "com.whatsapp", "वॉट्सऐप" to "com.whatsapp",
        "camera" to "", "कैमरा" to "",
        "gpay" to "com.google.android.apps.nbu.paisa.user", "google pay" to "com.google.android.apps.nbu.paisa.user", "जीपे" to "com.google.android.apps.nbu.paisa.user",
        "phonepe" to "com.phonepe.app", "phone pe" to "com.phonepe.app", "फोनपे" to "com.phonepe.app",
        "paytm" to "net.one97.paytm", "पेटीएम" to "net.one97.paytm",
        "maps" to "com.google.android.apps.maps", "map" to "com.google.android.apps.maps", "मैप" to "com.google.android.apps.maps",
        "settings" to "com.android.settings", "setting" to "com.android.settings", "सेटिंग" to "com.android.settings", "सेटिंग्स" to "com.android.settings",
        "shopify" to "com.shopify.mobile", "शॉपिफाई" to "com.shopify.mobile",
    )

    fun all(c: Context): List<App> {
        val pm = c.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0).map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName) }.distinctBy { it.pkg }
    }

    /** Returns a launch intent, or null if nothing installed matches. */
    fun launchIntent(c: Context, spoken: String): Pair<String, Intent>? {
        val key = spoken.trim().lowercase()
        if (key in setOf("camera", "कैमरा")) return "कैमरा" to Intent("android.media.action.STILL_IMAGE_CAMERA")
        aliases[key]?.let { pkg -> c.packageManager.getLaunchIntentForPackage(pkg)?.let { return spoken to it } }
        val apps = all(c)
        val hit = Fuzzy.best(spoken, apps, { it.label }, 0.7).firstOrNull()?.first ?: return null
        val intent = c.packageManager.getLaunchIntentForPackage(hit.pkg) ?: return null
        return hit.label to intent
    }
}
