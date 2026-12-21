package com.beta.assistant.control

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.beta.assistant.core.Text

data class Contact(val name: String, val number: String)

object Contacts {
    private var cache: List<Contact>? = null
    private var cachedAt = 0L

    fun all(c: Context): List<Contact> {
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val now = System.currentTimeMillis()
        cache?.let { if (now - cachedAt < 5 * 60_000) return it }
        val out = LinkedHashMap<String, Contact>()
        c.contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.IS_SUPER_PRIMARY), null, null,
            "${Phone.IS_SUPER_PRIMARY} DESC")?.use { cur ->
            while (cur.moveToNext()) {
                val name = cur.getString(0) ?: continue
                val num = cur.getString(1) ?: continue
                out.putIfAbsent(name.lowercase(), Contact(name, num))
            }
        }
        return out.values.toList().also { cache = it; cachedAt = now }
    }

    /**
     * Who did the user mean?  Returns a single contact, several close candidates, or nothing.
     * Spoken digits ("98765 43210 pe call") are treated as a number.
     */
    fun find(c: Context, spoken: String): List<Contact> {
        val digits = Text.digitsOnly(spoken)
        if (digits.count { it.isDigit() } >= 5) return listOf(Contact(digits, digits))
        val ranked = Fuzzy.best(spoken, all(c), { it.name })
        if (ranked.isEmpty()) return emptyList()
        val top = ranked.first().second
        // Clear winner → one contact. Otherwise up to 3 close ones so Beta can ask "kaun sa?"
        val close = ranked.filter { top - it.second < 0.04 }.map { it.first }.distinctBy { it.name }
        return close.take(3)
    }
}
