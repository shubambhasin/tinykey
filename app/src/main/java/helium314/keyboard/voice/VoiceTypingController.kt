// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.RichInputMethodManager

/**
 * Connects [VoiceTyping] to the keyboard: the mic key starts and stops it, and what it hears is written into the
 * text field. The sentence being spoken is shown as composing (underlined) text until it is final.
 */
class VoiceTypingController(private val ime: LatinIME) : VoiceTyping.Listener {
    private val voiceTyping = VoiceTyping(ime, this)

    /** Whether the next dictated text needs a space in front, to separate it from what is already there. */
    private var needsLeadingSpace = false

    val isListening: Boolean get() = voiceTyping.isListening

    fun toggle() {
        // The word being typed becomes final first, so dictation never overwrites it.
        if (!voiceTyping.isListening) ime.commitTypedWordForVoiceTyping()
        // Dictation is in the language of the keyboard in use: switch the keyboard to Hindi to speak Hindi.
        val keyboardLanguage = RichInputMethodManager.getInstance().currentSubtypeLocale.language
        voiceTyping.toggle(VoiceLanguage.forKeyboard(keyboardLanguage))
    }

    fun stop() = voiceTyping.stop()

    override fun onVoiceTypingChanged(isListening: Boolean) {
        if (isListening) {
            val before = ime.voiceConnection.getTextBeforeCursor(1, 0)
            needsLeadingSpace = !before.isNullOrEmpty() && !before.last().isWhitespace()
        } else {
            ime.voiceConnection.finishComposingText()
        }
        ime.onVoiceTypingChanged(isListening)
    }

    override fun onVoiceLevel(peak: Float) = ime.onVoiceLevel(peak)

    override fun onVoicePartial(text: String) {
        ime.voiceConnection.setComposingText(if (text.isEmpty()) "" else separated(text), 1)
    }

    override fun onVoiceCommit(text: String) {
        if (text.isEmpty()) return
        ime.voiceConnection.commitText(separated(text), 1)
        needsLeadingSpace = true
    }

    private fun separated(text: String) = if (needsLeadingSpace) " $text" else text
}
