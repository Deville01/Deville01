package com.beta.assistant.control

import com.beta.assistant.core.Text

/** Matches a spoken name ("राहुल", "rahul bhai") against names saved on the phone ("Rahul Sharma"). */
object Fuzzy {
    fun score(spoken: String, saved: String): Double {
        val a = Text.transliterate(Text.normalize(spoken))
        val b = Text.transliterate(Text.normalize(saved))
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 1.0
        val words = b.split(' ').filter { it.isNotBlank() }
        var best = Text.similarity(a, b)
        // spoken "rahul" vs saved "Rahul Sharma": compare word by word and against the first word(s)
        for (w in words) best = maxOf(best, Text.similarity(a, w) * 0.97)
        if (words.size > 1) best = maxOf(best, Text.similarity(a, words.take(a.split(' ').size).joinToString(" ")) * 0.98)
        best = maxOf(best, Text.similarity(Text.phoneticKey(a), Text.phoneticKey(b)) * 0.92)
        for (w in words) best = maxOf(best, Text.similarity(Text.phoneticKey(a), Text.phoneticKey(w)) * 0.9)
        if (b.startsWith(a) && a.length >= 3) best = maxOf(best, 0.9)
        return best
    }

    fun <T> best(spoken: String, items: List<T>, name: (T) -> String, min: Double = 0.72): List<Pair<T, Double>> =
        items.map { it to score(spoken, name(it)) }.filter { it.second >= min }.sortedByDescending { it.second }
}
