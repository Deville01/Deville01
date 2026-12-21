package com.beta.assistant.core

/** Text helpers: normalising Hindi/Hinglish/English speech and fuzzy-matching names offline. */
object Text {
    private val devanagariDigits = mapOf('०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4', '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9')

    fun normalize(raw: String): String {
        var s = raw.lowercase().map { devanagariDigits[it] ?: it }.joinToString("")
        s = s.replace("\u093C", "") // drop nukta so ज़/ज, फ़/फ compare equal
        s = s.replace(Regex("[,!?।|\"“”‘’;()\\[\\]]"), " ")
        s = s.replace(Regex("(?<!\\d)[.:]|[.:](?!\\d)"), " ") // keep "7:30" and "2.5", drop other dots/colons
        return s.replace(Regex("\\s+"), " ").trim()
    }

    // ---- Devanagari → rough Latin, good enough to match "राहुल" with "Rahul" ----
    private val vowels = mapOf(
        'अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u", 'ए' to "e", 'ऐ' to "ai",
        'ओ' to "o", 'औ' to "au", 'ऋ' to "ri", 'ऑ' to "o",
    )
    private val matras = mapOf(
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'े' to "e", 'ै' to "ai", 'ो' to "o",
        'ौ' to "au", 'ृ' to "ri", 'ॉ' to "o", 'ॅ' to "e",
    )
    private val consonants = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n", 'च' to "ch", 'छ' to "chh", 'ज' to "j",
        'झ' to "jh", 'ञ' to "n", 'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n", 'त' to "t",
        'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n", 'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh",
        'म' to "m", 'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh", 'ष' to "sh", 'स' to "s",
        'ह' to "h", 'ळ' to "l",
    )

    fun transliterate(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val cons = consonants[c]
            when {
                cons != null -> {
                    out.append(cons)
                    val next = s.getOrNull(i + 1)
                    when {
                        next == '्' -> i++ // halant: no inherent vowel
                        next != null && matras.containsKey(next) -> {}
                        next == 'ं' || next == 'ँ' -> out.append('a')
                        // inherent 'a' between consonants; none at the end of a word ("राहुल" → "rahul")
                        next != null && consonants.containsKey(next) -> out.append('a')
                        else -> {}
                    }
                }
                matras[c] != null -> out.append(matras[c])
                vowels[c] != null -> out.append(vowels[c])
                c == 'ं' || c == 'ँ' -> out.append('n')
                c == 'ः' -> out.append('h')
                c == '्' || c == '़' -> {}
                else -> out.append(c)
            }
            i++
        }
        return out.toString()
    }

    /** Loose phonetic key so spoken and written spellings meet: "Whatsapp" ≈ "watsap" ≈ "व्हाट्सएप". */
    fun phoneticKey(raw: String): String {
        var s = transliterate(raw.lowercase())
        s = s.replace(Regex("[^a-z0-9]"), "")
        val rules = listOf("ph" to "f", "w" to "v", "z" to "j", "q" to "k", "ck" to "k", "c" to "k", "x" to "ks",
            "kh" to "k", "gh" to "g", "jh" to "j", "th" to "t", "dh" to "d", "bh" to "b", "sh" to "s", "ee" to "i", "oo" to "u", "y" to "i")
        for ((a, b) in rules) s = s.replace(a, b)
        s = s.replace(Regex("(.)\\1+"), "$1")
        // drop vowels except the first letter: consonant skeleton is what survives accents
        return if (s.length <= 2) s else s[0] + s.substring(1).replace(Regex("[aeiou]"), "")
    }

    fun similarity(a: String, b: String): Double {
        val x = phoneticKey(a)
        val y = phoneticKey(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        val d = levenshtein(x, y)
        return 1.0 - d.toDouble() / maxOf(x.length, y.length)
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val tmp = dp[j]
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return dp[b.length]
    }

    // ---- Numbers spoken as words (Hindi + English) ----
    private val numberWords = mapOf(
        "ek" to 1, "one" to 1, "एक" to 1, "do" to 2, "two" to 2, "दो" to 2, "teen" to 3, "three" to 3, "तीन" to 3,
        "char" to 4, "chaar" to 4, "four" to 4, "चार" to 4, "paanch" to 5, "panch" to 5, "five" to 5, "पांच" to 5, "पाँच" to 5,
        "chhe" to 6, "che" to 6, "six" to 6, "छह" to 6, "छः" to 6, "saat" to 7, "seven" to 7, "सात" to 7,
        "aath" to 8, "eight" to 8, "आठ" to 8, "nau" to 9, "nine" to 9, "नौ" to 9, "das" to 10, "ten" to 10, "दस" to 10,
        "gyarah" to 11, "ग्यारह" to 11, "barah" to 12, "baarah" to 12, "बारह" to 12, "pandrah" to 15, "पंद्रह" to 15,
        "bees" to 20, "twenty" to 20, "बीस" to 20, "pachees" to 25, "पच्चीस" to 25, "tees" to 30, "thirty" to 30, "तीस" to 30,
        "chalis" to 40, "chaalis" to 40, "चालीस" to 40, "pachas" to 50, "pachaas" to 50, "पचास" to 50, "fifty" to 50,
        "aadha" to 30, "आधा" to 30, "half" to 30, "sau" to 100, "सौ" to 100, "hundred" to 100,
    )

    /** First number in the text, from digits or number words. */
    fun firstNumber(s: String): Int? {
        Regex("\\d+").find(s)?.let { return it.value.toIntOrNull() }
        for (w in s.split(' ')) numberWords[w]?.let { return it }
        return null
    }

    fun digitsOnly(s: String): String = s.filter { it.isDigit() || it == '+' }
}
