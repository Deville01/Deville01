package com.beta.assistant

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private lateinit var sp: SharedPreferences
    fun init(c: Context) {
        sp = c.getSharedPreferences("beta", Context.MODE_PRIVATE)
    }

    /** Always-on "Hey Beta" listening. */
    var wakeWord: Boolean
        get() = sp.getBoolean("wake", false)
        set(v) = sp.edit().putBoolean("wake", v).apply()

    /** Ask "bhej doon?" before sending SMS / WhatsApp. */
    var confirmMessages: Boolean
        get() = sp.getBoolean("confirm_msg", true)
        set(v) = sp.edit().putBoolean("confirm_msg", v).apply()

    /** Speech engine for commands: "auto" (phone's offline engine, falls back to Vosk) or "vosk". */
    var engine: String
        get() = sp.getString("engine", "auto")!!
        set(v) = sp.edit().putString("engine", v).apply()

    /** Wake-word sensitivity: phrases accepted. */
    var lastLog: String
        get() = sp.getString("log", "")!!
        set(v) = sp.edit().putString("log", v.takeLast(6000)).apply()

    fun log(line: String) {
        lastLog = "$lastLog\n$line".trim()
    }
}
