package com.phoneuse.voice

/**
 * Finds the assistant's name ("Hey Praveen") in what the speech recognizer heard.
 *
 * Recognizers write the same name in different scripts ("Praveen", "प्रवीण", "प्रविन"), so both the name and each
 * heard word are reduced to a [skeleton] first: Devanagari is transliterated to Latin, then vowels, "h" and repeated
 * letters are dropped. "Praveen" and "प्रवीण" both become "prvn". Plain JVM code, no Android types.
 */
object WakeWord {
    /** What was said after the name; empty when only the name was said (the command follows). */
    data class Match(val rest: String)

    private val DEVANAGARI: Map<Char, String> = HashMap<Char, String>().apply {
        // Independent vowels and vowel signs: vowels are dropped later, so one letter each is enough.
        for (c in "अआइईउऊएऐओऔऑािीुूेैोौॉ") put(c, "a")
        put('ऋ', "ri"); put('ृ', "ri")
        // Consonants.
        put('क', "k"); put('ख', "k"); put('ग', "g"); put('घ', "g"); put('ङ', "n")
        put('च', "C"); put('छ', "C"); put('ज', "j"); put('झ', "j"); put('ञ', "n")
        put('ट', "t"); put('ठ', "t"); put('ड', "d"); put('ढ', "d"); put('ण', "n")
        put('त', "t"); put('थ', "t"); put('द', "d"); put('ध', "d"); put('न', "n")
        put('प', "p"); put('फ', "f"); put('ब', "b"); put('भ', "b"); put('म', "m")
        put('य', "y"); put('र', "r"); put('ल', "l"); put('व', "v")
        put('श', "s"); put('ष', "s"); put('स', "s"); put('ह', "h")
        put('ं', "n"); put('ँ', "n"); put('ः', "h")
        // Virama and nukta only change how a consonant is written.
    }

    private val DIGRAPHS = listOf(
        "chh" to "C", "ch" to "C", "sh" to "s", "kh" to "k", "gh" to "g", "th" to "t",
        "dh" to "d", "bh" to "b", "jh" to "j", "ph" to "f",
    )

    /** The consonant outline of [text], the same for spellings that sound alike. */
    fun skeleton(text: String): String {
        val latin = StringBuilder()
        for (ch in text.lowercase()) {
            val mapped = DEVANAGARI[ch]
            if (mapped != null) latin.append(mapped) else if (ch in 'a'..'z') latin.append(ch)
        }
        var s = latin.toString()
        for ((from, to) in DIGRAPHS) s = s.replace(from, to)
        val out = StringBuilder()
        for (ch in s) {
            val m = when (ch) {
                'w' -> 'v'
                'z' -> 'j'
                'q', 'c', 'x' -> 'k'
                else -> ch
            }
            if (m in "aeiouyh") continue
            if (out.isNotEmpty() && out[out.length - 1] == m) continue
            out.append(m)
        }
        return out.toString()
    }

    /** True when [name] has enough consonants to be told apart from other words. */
    fun usable(name: String): Boolean = skeleton(name.filterNot { it.isWhitespace() }).length >= 2

    fun match(heard: String, name: String): Match? {
        val target = skeleton(name.filterNot { it.isWhitespace() })
        if (target.length < 2) return null
        val tokens = heard.split(Regex("[\\s,.!?।]+")).filter { it.isNotEmpty() }
        for (i in tokens.indices) {
            for (w in 1..3) {
                if (i + w > tokens.size) break
                val sk = skeleton(tokens.subList(i, i + w).joinToString(""))
                if (sk.isEmpty()) continue
                val close = target.length >= 4 && sk.length >= 3 && editDistance(sk, target) <= 1
                if (sk == target || close) return Match(tokens.drop(i + w).joinToString(" "))
            }
        }
        return null
    }

    private fun editDistance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            prev = cur
        }
        return prev[b.length]
    }
}
