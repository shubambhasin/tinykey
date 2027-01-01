// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

/**
 * Joins the text on both sides of a sentence that voice typing closed early (see VoiceTyping: a long sentence is
 * closed at a pause so that the recognizer never has to work out more than a few seconds again). The recognizer
 * treats the closed part as a speaker cut off mid-thought and the rest as a new sentence; here the "..." it adds is
 * removed and the capital letter it gives the next word is undone, so the text reads as the one sentence it is.
 */
class SentenceSeam {
    private var lowercasesNext = false

    /**
     * The last events of a recognition that was closed early, ready to be written. After this, the first word that
     * follows is written without its capital letter, unless the closed part ended a sentence by itself.
     */
    fun close(lastEvents: List<VoiceEvent>): List<VoiceEvent> {
        val events = continueWith(lastEvents).toMutableList()
        val lastCommit = events.indexOfLast { it is VoiceEvent.Commit && it.words.any { word -> word.text.isNotBlank() } }
        if (lastCommit < 0) {
            lowercasesNext = true
            return events
        }
        val words = (events[lastCommit] as VoiceEvent.Commit).words.toMutableList()
        val lastWord = words.indexOfLast { it.text.isNotBlank() }
        val text = words[lastWord].text
        val withoutDots = text.removeSuffix("...").removeSuffix("…")
        val endsSentence = withoutDots.length == text.length && text.last() in SENTENCE_ENDS
        words[lastWord] = VoiceWord(withoutDots, words[lastWord].joinsPrevious)
        events[lastCommit] = VoiceEvent.Commit(words.filter { it.text.isNotEmpty() })
        lowercasesNext = !endsSentence
        return events
    }

    /** Events of the recognition that follows an early close, with its first word joined to what came before. */
    fun continueWith(events: List<VoiceEvent>): List<VoiceEvent> {
        if (!lowercasesNext) return events
        return events.map { event ->
            when {
                !lowercasesNext -> event
                event is VoiceEvent.Partial -> VoiceEvent.Partial(joined(event.words))
                event is VoiceEvent.Commit && event.words.any { it.text.isNotBlank() } -> {
                    lowercasesNext = false   // the first words are final now: what follows is left as recognized
                    VoiceEvent.Commit(joined(event.words))
                }
                else -> event
            }
        }
    }

    companion object {
        private const val SENTENCE_ENDS = ".?!।。？！"

        /** [words] as they are written when they continue a sentence: the first one without its capital letter. */
        fun joined(words: List<VoiceWord>): List<VoiceWord> {
            val first = words.indexOfFirst { it.text.isNotBlank() }
            if (first < 0) return words
            val text = words[first].text
            // "I" keeps its capital, and so does a word in capitals (NASA). A name loses it here: the recognizer gives
            // every first word a capital, so a name cannot be told from any other word.
            val isPronounI = text == "I" || text.startsWith("I'") || text.startsWith("I’")
            val isCapitalized = text[0].isUpperCase() && (text.length == 1 || !text[1].isUpperCase())
            if (isPronounI || !isCapitalized) return words
            return words.toMutableList().also { it[first] = VoiceWord(text[0].lowercaseChar() + text.substring(1), words[first].joinsPrevious) }
        }
    }
}
