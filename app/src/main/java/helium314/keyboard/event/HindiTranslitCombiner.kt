// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.event

import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import java.util.ArrayList

/**
 * Hindi typed on a Latin (QWERTY) keyboard: the letters of the word being typed are kept, and the word is shown,
 * and committed, in Devanagari. See [HindiTransliterator] for how a word is converted.
 */
class HindiTranslitCombiner(
    private val transliterator: HindiTransliterator = shared
) : Combiner {
    /** The Latin letters of the word being typed. */
    private val typed = StringBuilder()

    override fun processEvent(previousEvents: ArrayList<Event>?, event: Event): Event {
        if (event.keyCode == KeyCode.SHIFT) return event   // shift changes nothing about the word

        if (event.keyCode == KeyCode.DELETE) {
            if (typed.isEmpty()) return event   // nothing being typed: delete in the text field as usual
            typed.setLength(typed.length - 1)
            if (typed.isNotEmpty()) return Event.createConsumedEvent(event)
            // The last letter is gone. As the Hangul and Khipro combiners do, answer with a space keypress chained
            // to the delete: it ends the composition without the delete also eating a character of the text.
            return Event.createHardwareKeypressEvent(0x20, Constants.CODE_SPACE, 0, event, event.isKeyRepeat)
        }

        val codePoint = event.codePoint
        val isLetter = codePoint in 'a'.code..'z'.code || codePoint in 'A'.code..'Z'.code
        if (event.isFunctionalKeyEvent || !isLetter) {
            // A space, punctuation, a digit or a function key ends the word: it is committed in Devanagari, and
            // the key that ended it is handled after it.
            if (typed.isEmpty()) return event
            val word = transliterator.convert(typed.toString())
            typed.setLength(0)
            return Event.createSoftwareTextEvent(word, KeyCode.MULTIPLE_CODE_POINTS, event)
        }

        typed.appendCodePoint(codePoint)
        return Event.createConsumedEvent(event)
    }

    override val combiningStateFeedback: CharSequence
        get() = if (typed.isEmpty()) "" else transliterator.convert(typed.toString())

    override fun reset() {
        typed.setLength(0)
    }

    companion object {
        private const val LEXICON_ASSET = "hi_translit.tsv"

        /** Loaded on first use and shared: the lexicon is about 13,000 lines. */
        val shared: HindiTransliterator by lazy {
            val lines = try {
                Settings.getCurrentContext().assets.open(LEXICON_ASSET).bufferedReader().use { it.readLines() }
            } catch (e: Exception) {
                // Without the lexicon every word is converted by sound, which still gives readable Hindi.
                Log.e("HindiTranslitCombiner", "could not read $LEXICON_ASSET", e)
                emptyList()
            }
            HindiTransliterator(lines.asSequence())
        }
    }
}
