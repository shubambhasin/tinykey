// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.event

/**
 * Turns Hindi typed in Latin letters into Devanagari: "namaste" to नमस्ते, "kya haal hai" to क्या हाल है.
 *
 * People spell Hindi in Latin letters loosely ("karna" for करना, "nahi" for नहीं, "acha" or "accha" for अच्छा), which
 * a letter-by-letter conversion gets wrong. So a word is first looked up: it is reduced to a rough [skeleton] of its
 * sounds, and the [lexicon] maps skeletons to the most common Hindi word with that skeleton. Only a word the lexicon
 * does not know is converted by sound.
 *
 * @param lexicon the lines of hi_translit.tsv, "skeleton<TAB>word". A skeleton starting with "~" is a loose spelling
 * and is used only when nothing matches exactly. tools/hindi_translit/make_lexicon.py builds the file and holds the
 * Devanagari side of the skeleton rules, which must stay in step with [skeleton] here.
 */
class HindiTransliterator(lexicon: Sequence<String>) {
    private val exact = HashMap<String, String>()
    private val loose = HashMap<String, String>()

    init {
        for (line in lexicon) {
            val tab = line.indexOf('\t')
            if (tab <= 0) continue
            val word = line.substring(tab + 1)
            if (line[0] == '~') loose[line.substring(1, tab)] = word else exact[line.substring(0, tab)] = word
        }
    }

    /** One word in Latin letters, as Devanagari. Anything that is not a letter is left where it is. */
    fun convert(latin: String): String {
        val word = latin.lowercase()
        if (word.none { it in 'a'..'z' }) return latin
        COMMON_SPELLINGS[word]?.let { return it }
        val skeleton = skeleton(word)
        val withoutDoubles = skeleton.replace(DOUBLED, "$1")   // "acha" for "accha"
        return exact[skeleton] ?: loose[skeleton] ?: exact[withoutDoubles] ?: loose[withoutDoubles] ?: bySound(word)
    }

    companion object {
        private val VOWELS = setOf("A", "E", "O", "i", "u", "e", "o")
        private val LABIALS = setOf("p", "f", "b", "B")
        private val DOUBLED = Regex("([^AEOiueo])\\1")

        // Longest first. Every sound becomes one character, so that "kh" (ख, written K) cannot be confused with
        // k then h (as in कहना).
        private val SKELETON_SOUNDS = listOf(
            "cchh" to "cc", "chh" to "c", "cch" to "cc", "ch" to "c",
            "kh" to "K", "gh" to "G", "jh" to "J", "th" to "T", "dh" to "D", "bh" to "B", "sh" to "S", "ph" to "f",
            "gy" to "Y",
            "aa" to "A", "ai" to "E", "au" to "O", "ou" to "O", "ee" to "i", "ii" to "i", "oo" to "u", "uu" to "u", "ei" to "e",
            "a" to "a", "i" to "i", "u" to "u", "e" to "e", "o" to "o",
            "c" to "k", "q" to "k", "w" to "v", "x" to "ks",
        )

        // Everyday spellings whose letters say something else than the word: the u of "hum" and the e of "behen"
        // stand for the silent vowel, and "yeh" and "woh" end in a letter that is barely spoken.
        private val COMMON_SPELLINGS = mapOf(
            "hum" to "हम", "dus" to "दस", "behen" to "बहन", "bahen" to "बहन", "yeh" to "यह", "woh" to "वह",
            "kyu" to "क्यों", "kyun" to "क्यों", "kyon" to "क्यों", "nhi" to "नहीं", "hu" to "हूँ", "hun" to "हूँ",
            "hoon" to "हूँ", "mai" to "मैं", "h" to "है", "k" to "के", "m" to "में",
        )

        /** The sounds of a word typed in lower-case Latin letters, as the lexicon keys them. */
        fun skeleton(word: String): String {
            val sounds = ArrayList<String>()
            var i = 0
            while (i < word.length) {
                if (word[i] !in 'a'..'z') {
                    i++
                    continue
                }
                val match = SKELETON_SOUNDS.firstOrNull { word.startsWith(it.first, i) }
                sounds.add(match?.second ?: word[i].toString())
                i += match?.first?.length ?: 1
            }
            for (index in 0 until sounds.size - 1) {
                if (sounds[index] == "m" && sounds[index + 1] in LABIALS) sounds[index] = "n"   // "sambhav", "sanbhav"
            }
            val kept = ArrayList<String>()
            for ((index, sound) in sounds.withIndex()) {
                if (sound != "a") {
                    kept.add(sound)
                } else if (index == 0 || index == sounds.lastIndex || sounds[index + 1] in VOWELS) {
                    // An a that starts or ends a word, or runs into another vowel ("jao"), is a long a. Elsewhere
                    // inside a word it may be the silent vowel every consonant carries, so it says nothing.
                    kept.add("A")
                }
            }
            val out = StringBuilder()
            for ((index, sound) in kept.withIndex()) {
                // the y of "kiya" and "liye" is not written in किया and लिए as the lexicon keys them
                val isGlide = sound == "y" && index > 0 && kept[index - 1] == "i" && kept.getOrNull(index + 1) in VOWELS
                if (!isGlide) out.append(sound)
            }
            return out.toString()
        }

        // ---- Conversion by sound, for words the lexicon does not know (names, English words) ----

        private val CONSONANT_LETTERS = listOf(
            "chh" to "छ", "kh" to "ख", "gh" to "घ", "ch" to "च", "jh" to "झ", "th" to "थ", "dh" to "ध", "ph" to "फ",
            "bh" to "भ", "sh" to "श",
            "k" to "क", "g" to "ग", "c" to "क", "j" to "ज", "t" to "ट", "d" to "ड", "n" to "न", "p" to "प", "f" to "फ़",
            "b" to "ब", "m" to "म", "y" to "य", "r" to "र", "l" to "ल", "v" to "व", "w" to "व", "s" to "स", "h" to "ह",
            "z" to "ज़", "q" to "क़", "x" to "क्स",
        )
        /** Spelling, the letter when the vowel stands alone, and the sign when it follows a consonant. */
        private val VOWEL_LETTERS = listOf(
            Triple("aa", "आ", "ा"), Triple("ai", "ऐ", "ै"), Triple("au", "औ", "ौ"), Triple("ee", "ई", "ी"),
            Triple("ii", "ई", "ी"), Triple("oo", "ऊ", "ू"), Triple("uu", "ऊ", "ू"),
            Triple("a", "अ", ""), Triple("i", "इ", "ि"), Triple("u", "उ", "ु"), Triple("e", "ए", "े"), Triple("o", "ओ", "ो"),
        )
        private const val JOINER = "्"   // joins two consonants with no vowel between them

        /** Letter by letter: each consonant, joined to the next when no vowel is typed between them. */
        fun bySound(word: String): String {
            val out = StringBuilder()
            var afterConsonant = false
            var i = 0
            while (i < word.length) {
                val vowel = VOWEL_LETTERS.firstOrNull { word.startsWith(it.first, i) }
                val consonant = if (vowel == null) CONSONANT_LETTERS.firstOrNull { word.startsWith(it.first, i) } else null
                when {
                    vowel != null -> {
                        val endsWord = i + vowel.first.length == word.length
                        // a written a at the end of a word is long: "mera", "naya"
                        out.append(if (!afterConsonant) vowel.second else if (vowel.first == "a" && endsWord) "ा" else vowel.third)
                        afterConsonant = false
                        i += vowel.first.length
                    }
                    consonant != null -> {
                        if (afterConsonant) out.append(JOINER)
                        out.append(consonant.second)
                        afterConsonant = true
                        i += consonant.first.length
                    }
                    else -> {
                        out.append(word[i])
                        afterConsonant = false
                        i++
                    }
                }
            }
            return out.toString()
        }
    }
}
