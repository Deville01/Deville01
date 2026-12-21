package com.beta.assistant.core

/** Understands short follow-up answers: "haan bhej do", "nahi", "doosra wala". */
object Answers {
    private val yes = listOf("haan", "han", "ha", "haa", "hanji", "yes", "yeah", "ok", "okay", "theek", "thik", "sahi", "bhej", "bhejo", "kar do", "kardo", "send", "हाँ", "हां", "हा", "जी हाँ", "हाँ जी", "ठीक", "सही", "भेज", "भेजो", "कर दो", "ओके", "यस")
    private val no = listOf("nahi", "nahin", "na", "no", "mat", "cancel", "ruko", "rehne", "chhodo", "नहीं", "नही", "ना", "मत", "रुको", "रहने", "छोड़ो", "कैंसल", "नो")
    private val ordinals = mapOf(
        "pehla" to 1, "pahla" to 1, "pehle" to 1, "first" to 1, "पहला" to 1, "पहले" to 1, "पहली" to 1,
        "doosra" to 2, "dusra" to 2, "doosre" to 2, "second" to 2, "दूसरा" to 2, "दूसरे" to 2, "दूसरी" to 2,
        "teesra" to 3, "tisra" to 3, "third" to 3, "तीसरा" to 3, "तीसरे" to 3, "तीसरी" to 3,
    )

    private fun words(s: String) = Text.normalize(s).split(' ')

    /** true = yes, false = no, null = unclear. "No" wins over "yes" ("nahi, mat bhejo"). */
    fun yesNo(heard: String): Boolean? {
        val s = Text.normalize(heard)
        val w = words(heard)
        if (no.any { it in w || (it.contains(' ') && s.contains(it)) }) return false
        if (yes.any { it in w || (it.contains(' ') && s.contains(it)) }) return true
        return null
    }

    /** "doosra", "2", "number do" → 2. */
    fun choice(heard: String): Int? {
        for (x in words(heard)) ordinals[x]?.let { return it }
        return Text.firstNumber(Text.normalize(heard))
    }
}
