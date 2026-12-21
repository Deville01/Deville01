package com.beta.assistant.core

/** Everything Beta knows how to do. Pure Kotlin, no Android — so it can be unit-tested anywhere. */
sealed class Command {
    data class Call(val who: String) : Command()
    data class Sms(val who: String, val text: String) : Command()
    data class WhatsApp(val who: String, val text: String) : Command()
    data class Toggle(val target: Target, val on: Boolean?) : Command() // on = null → flip
    data class Volume(val action: Level) : Command()
    data class Brightness(val action: Level) : Command()
    data class OpenApp(val name: String) : Command()
    data class Alarm(val hour: Int, val minute: Int) : Command()
    data class Timer(val seconds: Int) : Command()
    data class Media(val action: MediaAction) : Command()
    data class Global(val action: GlobalAction) : Command()
    data object Wallpaper : Command()
    data object ReadMessages : Command()
    data object Time : Command()
    data object Date : Command()
    data object Battery : Command()
    data object AnswerCall : Command()
    data object EndCall : Command()
    data object Help : Command()
    data object Cancel : Command()
    data class Unknown(val heard: String) : Command()

    enum class Target { WIFI, BLUETOOTH, MOBILE_DATA, HOTSPOT, AIRPLANE, LOCATION, FLASHLIGHT, DND, ROTATION }
    enum class MediaAction { PLAY, PAUSE, NEXT, PREVIOUS }
    enum class GlobalAction { HOME, BACK, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, LOCK, SCREENSHOT }
    sealed class Level {
        data object Up : Level()
        data object Down : Level()
        data object Max : Level()
        data object Mute : Level()
        data class Percent(val value: Int) : Level()
    }
}

object CommandParser {
    private fun has(s: String, vararg words: String) = words.any { w -> Regex("(^|\\s)${Regex.escape(w)}($|\\s)").containsMatchIn(s) }
    private fun hasPart(s: String, vararg parts: String) = parts.any { s.contains(it) }

    private val fillers = listOf(
        "hey beta", "hi beta", "ok beta", "hello beta", "हे बेटा", "हाय बेटा", "ओके बेटा", "beta", "बेटा",
        "please", "plz", "zara", "jara", "ज़रा", "जरा", "yaar", "यार", "जी", "ji",
    )

    private val ON = arrayOf("on", "chalu", "chaalu", "start", "enable", "kholo", "jalao", "ऑन", "आन", "चालू", "शुरू", "जलाओ", "खोलो", "चला")
    private val OFF = arrayOf("off", "band", "bandh", "disable", "stop", "bujhao", "ऑफ", "आफ", "बंद", "बन्द", "बुझाओ", "हटाओ")

    private val targets = linkedMapOf(
        Command.Target.WIFI to arrayOf("wifi", "wi-fi", "wi fi", "वाईफाई", "वाई फाई", "वायफाय", "वाईफ़ाई", "वाई-फाई", "वाइफाइ"),
        Command.Target.BLUETOOTH to arrayOf("bluetooth", "blue tooth", "ब्लूटूथ", "ब्लू टूथ", "ब्लुटुथ"),
        Command.Target.MOBILE_DATA to arrayOf("mobile data", "data", "internet", "net", "मोबाइल डाटा", "डाटा", "डेटा", "इंटरनेट", "नेट"),
        Command.Target.HOTSPOT to arrayOf("hotspot", "hot spot", "हॉटस्पॉट", "हॉट स्पॉट", "हॉटस्पॉट"),
        Command.Target.AIRPLANE to arrayOf("airplane", "aeroplane", "flight mode", "flight", "एयरप्लेन", "फ्लाइट मोड", "फ्लाइट", "हवाई जहाज"),
        Command.Target.LOCATION to arrayOf("location", "gps", "लोकेशन", "जीपीएस"),
        Command.Target.FLASHLIGHT to arrayOf("flashlight", "flash light", "torch", "flash", "टॉर्च", "टार्च", "फ्लैशलाइट", "फ्लैश", "बत्ती"),
        Command.Target.DND to arrayOf("dnd", "do not disturb", "silent mode", "silent", "डू नॉट डिस्टर्ब", "साइलेंट"),
        Command.Target.ROTATION to arrayOf("auto rotate", "rotation", "rotate", "ऑटो रोटेट", "रोटेशन"),
    )

    fun parse(raw: String): Command {
        var s = Text.normalize(raw)
        for (f in fillers) s = s.replace(Regex("(^|\\s)${Regex.escape(f)}(?=$|\\s)"), " ")
        s = s.replace(Regex("\\s+"), " ").trim()
        if (s.isEmpty()) return Command.Unknown(raw)

        // ---- cancel / help ----
        if (s in setOf("cancel", "ruko", "rehne do", "kuch nahi", "chhodo", "रुको", "रहने दो", "कुछ नहीं", "छोड़ो", "छोडो", "stop", "nothing")) return Command.Cancel
        if (hasPart(s, "kya kar sakte", "kya kya kar", "what can you do", "help", "क्या कर सकते", "क्या क्या कर", "मदद")) return Command.Help

        // ---- incoming call ----
        if (has(s, "call", "phone", "कॉल", "फोन", "फ़ोन") && hasPart(s, "utha", "uthao", "receive", "answer", "pick", "उठा", "रिसीव")) return Command.AnswerCall
        if (has(s, "call", "phone", "कॉल", "फोन") && hasPart(s, "kaat", "kato", "cut", "end", "rakh", "reject", "काट", "कट", "रख", "बंद")) return Command.EndCall

        // ---- messages ----
        if (hasPart(s, "padho", "padh ke", "sunao", "read", "पढ़ो", "पढो", "पढ़ के", "सुनाओ", "बताओ") &&
            hasPart(s, "message", "msg", "मैसेज", "मेसेज", "संदेश", "notification", "नोटिफिकेशन")
        ) return Command.ReadMessages
        // "mere messages", "koi naya message?" — about messages, but not sending one
        if (hasPart(s, "message", "msg", "मैसेज", "मेसेज") && hasPart(s, "mere", "naye", "naya", "koi", "मेरे", "नए", "नया", "कोई", "aaya", "आया") &&
            !hasPart(s, "bhej", "send", "likh", "भेज", "लिख")
        ) return Command.ReadMessages

        val isWhatsApp = hasPart(s, "whatsapp", "whats app", "watsapp", "व्हाट्सएप", "व्हाट्सऐप", "वॉट्सऐप", "व्हाट्सअप", "वाट्सएप")
        val isMsg = isWhatsApp || hasPart(s, "message", "msg", "sms", "text", "मैसेज", "मेसेज", "एसएमएस", "संदेश")
        if (isMsg && !hasPart(s, "padho", "पढ़ो")) {
            val (who, text) = splitMessage(s)
            if (who.isNotBlank()) return if (isWhatsApp) Command.WhatsApp(who, text) else Command.Sms(who, text)
        }

        // ---- phone-level actions that mention "phone" but aren't calls ----
        val addressed = has(s, "ko", "को")
        if (!addressed) {
            if (hasPart(s, "mute", "म्यूट")) return Command.Volume(Command.Level.Mute)
            if (hasPart(s, "screenshot", "screen shot", "स्क्रीनशॉट", "स्क्रीन शॉट")) return Command.Global(Command.GlobalAction.SCREENSHOT)
            if (hasPart(s, "lock", "लॉक")) return Command.Global(Command.GlobalAction.LOCK)
        }

        // ---- calls ----  ("phone silent karo" / "phone ka wifi band" are settings, not calls)
        val aboutSetting = !addressed && targets.values.any { ws -> ws.any { has(s, it) } }
        if (!aboutSetting && has(s, "call", "phone", "dial", "कॉल", "फोन", "फ़ोन", "डायल") || hasPart(s, "phone laga", "फोन लगा", "call laga", "कॉल लगा", "baat karao", "बात कराओ", "बात करवाओ")) {
            val who = extractCallee(s)
            if (who.isNotBlank()) return Command.Call(who)
        }

        // ---- toggles ----
        for ((target, words) in targets) {
            if (target == Command.Target.MOBILE_DATA && !has(s, *words)) continue
            if (words.any { s.contains(it) }) {
                // "flash" is also part of "flashlight" etc; "data" shouldn't catch "update"
                val on = when {
                    has(s, *OFF) -> false
                    has(s, *ON) -> true
                    // "silent kar do" / "DND laga do" always means turn it on, never flip
                    target == Command.Target.DND && hasPart(s, "kar", "laga", "कर", "लगा") -> true
                    else -> null
                }
                if (on != null || hasPart(s, "toggle", "karo", "kar do", "करो", "कर दो")) return Command.Toggle(target, on)
                // Just the name ("wifi", "मोबाइल डाटा") → flip it
                var rest = s
                for (w in words.sortedByDescending { it.length }) rest = rest.replace(w, " ")
                if (rest.split(' ').count { it.isNotBlank() } <= 1) return Command.Toggle(target, null)
            }
        }

        // ---- volume / brightness ----
        val isVolume = hasPart(s, "volume", "awaaz", "awaz", "aawaz", "sound", "आवाज", "आवाज़", "वॉल्यूम", "वॉल्यूम")
        val isBright = hasPart(s, "brightness", "roshni", "light kam", "light badha", "ब्राइटनेस", "रोशनी")
        if (isVolume || isBright) {
            val level = parseLevel(s)
            if (level != null) return if (isVolume) Command.Volume(level) else Command.Brightness(level)
        }
        if (hasPart(s, "mute", "म्यूट")) return Command.Volume(Command.Level.Mute)

        // ---- wallpaper ----
        if (hasPart(s, "wallpaper", "wall paper", "वॉलपेपर", "वालपेपर", "background", "बैकग्राउंड")) return Command.Wallpaper

        // ---- alarm / timer ----
        if (hasPart(s, "alarm", "अलार्म", "jagana", "jaga dena", "जगाना", "जगा देना", "उठा देना")) {
            parseTime(s)?.let { (h, m) -> return Command.Alarm(h, m) }
        }
        if (hasPart(s, "timer", "टाइमर")) return Command.Timer(parseDuration(s) ?: 0) // 0 → Beta asks "kitne minute?"

        // ---- media ----
        if (hasPart(s, "next song", "agla gaana", "agla gana", "next", "अगला", "नेक्स्ट", "skip")) return Command.Media(Command.MediaAction.NEXT)
        if (hasPart(s, "previous", "pichla", "पिछला", "प्रीवियस")) return Command.Media(Command.MediaAction.PREVIOUS)
        if (hasPart(s, "gaana", "gana", "song", "music", "गाना", "गाने", "म्यूजिक", "म्यूज़िक")) {
            return if (has(s, *OFF) || hasPart(s, "pause", "ruko", "रोको", "पॉज़", "पॉज")) Command.Media(Command.MediaAction.PAUSE)
            else Command.Media(Command.MediaAction.PLAY)
        }
        if (s in setOf("pause", "play", "पॉज़", "पॉज", "प्ले")) return Command.Media(if (s.startsWith("p") && s != "play" && s != "प्ले") Command.MediaAction.PAUSE else Command.MediaAction.PLAY)

        // ---- system ----
        if (hasPart(s, "screenshot", "screen shot", "स्क्रीनशॉट", "स्क्रीन शॉट")) return Command.Global(Command.GlobalAction.SCREENSHOT)
        if (hasPart(s, "lock", "लॉक")) return Command.Global(Command.GlobalAction.LOCK)
        if (hasPart(s, "home screen", "home par", "home pe", "go home", "होम")) return Command.Global(Command.GlobalAction.HOME)
        if (hasPart(s, "recent", "रीसेंट")) return Command.Global(Command.GlobalAction.RECENTS)
        if (s in setOf("back", "go back", "peeche", "peeche jao", "वापस", "पीछे", "पीछे जाओ", "वापस जाओ")) return Command.Global(Command.GlobalAction.BACK)
        if (hasPart(s, "notification dikhao", "notifications", "नोटिफिकेशन दिखाओ")) return Command.Global(Command.GlobalAction.NOTIFICATIONS)
        if (hasPart(s, "quick settings", "control center", "क्विक सेटिंग")) return Command.Global(Command.GlobalAction.QUICK_SETTINGS)

        // ---- info ----
        if (hasPart(s, "battery", "बैटरी", "charge kitna", "चार्ज")) return Command.Battery
        if (hasPart(s, "kitne baje", "time kya", "samay", "what time", "time batao", "कितने बजे", "टाइम क्या", "समय", "टाइम बताओ", "टाइम")) return Command.Time
        if (hasPart(s, "date", "tarikh", "taarikh", "aaj kya din", "kaunsa din", "तारीख", "डेट", "कौन सा दिन", "आज क्या दिन")) return Command.Date

        // ---- open app (last, it's the most general) ----
        val openVerbs = listOf("kholo", "khol do", "khol", "open karo", "open kar do", "open", "chalao", "chala do", "launch", "start karo",
            "खोलो", "खोल दो", "खोल", "ओपन करो", "ओपन कर दो", "ओपन", "चलाओ", "चला दो")
        for (v in openVerbs) {
            if (s.contains(v)) {
                val name = s.replace(v, " ").replace(Regex("(^|\\s)(app|ऐप|एप|application|ko|को|mera|मेरा)(?=$|\\s)"), " ").replace(Regex("\\s+"), " ").trim()
                if (name.isNotBlank()) return Command.OpenApp(name)
            }
        }
        return Command.Unknown(raw)
    }

    // "rahul ko message bhejo ki main aa raha hoon" / "send message to rahul saying hi" / "राहुल को मैसेज भेजो कि ..."
    private fun splitMessage(s: String): Pair<String, String> {
        var text = ""
        var head = s
        val sep = Regex("(^|\\s)(ki|ke|that|saying|bolo ki|likho ki|कि|की|के|बोलो कि|लिखो कि|लिखो|बोलो)\\s")
        val verb = Regex("(^|\\s)(message|msg|sms|text|whatsapp|whats app|watsapp|मैसेज|मेसेज|एसएमएस|संदेश|व्हाट्सएप|व्हाट्सऐप|वॉट्सऐप|व्हाट्सअप|वाट्सएप)(\\s|$)")
        val vm = verb.find(s)
        if (vm != null) {
            val after = s.substring(vm.range.last + 1)
            val sm = sep.find(" $after")
            if (sm != null) {
                text = " $after".substring(sm.range.last + 1).trim()
                head = s.substring(0, vm.range.last + 1) + " " + " $after".substring(0, sm.range.first)
            } else {
                // "rahul ko whatsapp karo main aa raha hoon" → text after the verb phrase
                val rest = after.replace(Regex("^\\s*(bhejo|bhej do|karo|kar do|send karo|भेजो|भेज दो|करो|कर दो)\\s*"), "")
                if (rest != after) text = rest.trim()
                head = s.substring(0, vm.range.first)
            }
        }
        var who = ""
        Regex("(.+?)\\s(ko|को)(\\s|$)").find(head.trim())?.let { who = it.groupValues[1] }
        if (who.isBlank()) Regex("(to|send to|message to)\\s(.+)").find(head)?.let { who = it.groupValues[2] }
        if (who.isBlank()) who = head
        who = cleanName(who)
        return who to text
    }

    private fun extractCallee(s: String): String {
        Regex("(.+?)\\s(ko|को|pe|पे|par|पर)\\s").find("$s ")?.let { return cleanName(it.groupValues[1]) }
        Regex("(call|dial|phone)\\s(.+)").find(s)?.let { return cleanName(it.groupValues[2]) }
        return cleanName(s)
    }

    private val nameNoise = Regex(
        "(^|\\s)(call|phone|dial|karo|kar do|lagao|laga do|message|msg|sms|text|whatsapp|bhejo|bhej do|send|to|mujhe|mere|meri|mera|" +
            "कॉल|फोन|फ़ोन|डायल|करो|कर दो|लगाओ|लगा दो|मैसेज|मेसेज|भेजो|भेज दो|मुझे|मेरे|मेरी|मेरा|से|बात|कराओ|करवाओ|baat|karao|se)(?=$|\\s)",
    )

    private fun cleanName(s: String): String {
        var r = s
        repeat(3) { r = r.replace(nameNoise, " ") }
        return r.replace(Regex("\\s+"), " ").trim()
    }

    private fun parseLevel(s: String): Command.Level? {
        Regex("(\\d{1,3})\\s*(%|percent|pratishat|प्रतिशत|परसेंट)").find(s)?.let { return Command.Level.Percent(it.groupValues[1].toInt().coerceIn(0, 100)) }
        return when {
            hasPart(s, "full", "max", "poora", "pura", "फुल", "पूरा", "पूरी", "सबसे ज्यादा") -> Command.Level.Max
            hasPart(s, "mute", "म्यूट", "bilkul band", "बिल्कुल बंद") -> Command.Level.Mute
            hasPart(s, "badha", "badhao", "jyada", "zyada", "up", "increase", "tez", "बढ़ा", "बढा", "ज्यादा", "ज़्यादा", "तेज", "ऊपर") -> Command.Level.Up
            hasPart(s, "kam", "ghata", "down", "decrease", "dheere", "dhimi", "low", "कम", "घटा", "धीमी", "धीरे", "नीचे") -> Command.Level.Down
            // "brightness 20", "आवाज़ 7 पर" → a bare number is a percentage
            else -> Regex("(^|\\s)(\\d{1,3})($|\\s)").find(s)?.let { Command.Level.Percent(it.groupValues[2].toInt().coerceIn(0, 100)) }
        }
    }

    /** "subah 6 baje", "6:30 am", "शाम 7 बजे", "7 baje" → 24h time. */
    fun parseTime(s: String): Pair<Int, Int>? {
        var hour: Int
        var minute = 0
        val hm = Regex("(\\d{1,2})[:.](\\d{2})").find(s)
        if (hm != null) {
            hour = hm.groupValues[1].toInt(); minute = hm.groupValues[2].toInt()
        } else {
            val n = Regex("(\\d{1,2})\\s*(baje|बजे|o'?clock|am|pm|a m|p m|बज)").find(s)?.groupValues?.get(1)?.toInt()
                ?: Text.firstNumber(s) ?: return null
            hour = n
            if (hasPart(s, "saade", "साढ़े", "साढे")) minute = 30
            if (hasPart(s, "sawa", "सवा")) minute = 15
            if (hasPart(s, "paune", "पौने")) { minute = 45; hour -= 1 }
        }
        val pm = hasPart(s, "pm", "p m", "shaam", "sham", "raat", "dopahar", "dopehar", "शाम", "रात", "दोपहर", "evening", "night")
        val am = hasPart(s, "am", "a m", "subah", "सुबह", "morning")
        if (pm && hour in 1..11 && !(hasPart(s, "raat", "रात") && hour <= 4)) hour += 12
        if (am && hour == 12) hour = 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    /** "5 minute", "1 ghanta", "30 second", "डेढ़ घंटे" → seconds. */
    fun parseDuration(s: String): Int? {
        val n = Text.firstNumber(s) ?: if (hasPart(s, "dedh", "डेढ़", "डेढ")) 1 else return null
        val extra = if (hasPart(s, "dedh", "डेढ़", "डेढ")) 30 else 0
        return when {
            hasPart(s, "ghant", "hour", "घंट") -> n * 3600 + extra * 60
            hasPart(s, "second", "sec", "सेकंड", "सेकेंड") -> n
            else -> n * 60 + extra
        }
    }
}
