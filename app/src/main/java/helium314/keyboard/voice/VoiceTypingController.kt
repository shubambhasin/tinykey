// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.content.Intent
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import helium314.keyboard.latin.utils.locale
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.RichInputMethodManager
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.SubtypeSettings

/**
 * Connects [VoiceTyping] to the keyboard: the mic key starts and stops it, a panel covers the keys while it
 * listens, and what it hears is written into the text field. The sentence being spoken is shown as composing
 * (underlined) text until it is final.
 */
class VoiceTypingController(private val ime: LatinIME) : VoiceTyping.Listener {
    private val voiceTyping = VoiceTyping(ime, this)
    private var panel: VoicePanelView? = null

    /** Whether the next dictated text needs a space in front, to separate it from what is already there. */
    private var needsLeadingSpace = false
    /** The same, as it was when this dictation started. */
    private var neededLeadingSpaceAtStart = false
    /** How many characters this dictation has written, and how many of them the last sentence is. */
    private var writtenLength = 0
    private var lastSentenceLength = 0

    val isListening: Boolean get() = voiceTyping.isListening

    fun toggle() {
        if (voiceTyping.isListening) return voiceTyping.stop()
        // The word being typed becomes final first, so dictation never overwrites it.
        ime.commitTypedWordForVoiceTyping()
        // Dictation starts in the language of the keyboard in use; English when there is no voice model for it.
        val catalog = VoiceCatalog.get(ime)
        val files = VoiceModelFiles(ime)
        val language = catalog.forKeyboard(RichInputMethodManager.getInstance().currentSubtypeLocale) ?: catalog.english
        if (!files.isInstalled(language)) {
            // Only English comes inside the app. Say what is missing and open the screen that downloads it.
            Toast.makeText(ime, ime.getString(R.string.voice_language_needed, language.displayName), Toast.LENGTH_LONG).show()
            ime.startActivity(VoiceLanguagesActivity.intent(ime, language).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        // If other keyboards the user has turned on can be dictated in too (and are on the phone), the first
        // seconds of speech decide between them.
        val alternatives = SubtypeSettings.getEnabledSubtypes()
            .mapNotNull { catalog.forKeyboard(it.locale()) }
            .distinct()
            .filter { it != language && files.isInstalled(it) }
        voiceTyping.start(language, alternatives)
    }

    fun stop() = voiceTyping.stop()

    override fun onVoiceTypingChanged(isListening: Boolean, language: VoiceLanguage) {
        if (isListening) {
            val before = ime.voiceConnection.getTextBeforeCursor(1, 0)
            needsLeadingSpace = !before.isNullOrEmpty() && !before.last().isWhitespace()
            neededLeadingSpaceAtStart = needsLeadingSpace
            writtenLength = 0
            lastSentenceLength = 0
            showPanel(language)
        } else {
            ime.voiceConnection.finishComposingText()
            hidePanel()
        }
        // A short buzz on start and a longer one on stop, so neither needs a look at the screen.
        AudioAndHapticFeedbackManager.getInstance().vibrate(if (isListening) 15L else 35L)
        ime.onVoiceTypingChanged(isListening)
    }

    override fun onVoiceLevel(peak: Float) {
        panel?.setLevel(peak)
        ime.onVoiceLevel(peak)
    }

    override fun onVoicePartial(text: String) {
        ime.voiceConnection.setComposingText(if (text.isEmpty()) "" else separated(text), 1)
    }

    override fun onVoiceCommit(text: String) {
        if (text.isEmpty()) return
        when (VoiceCommand.of(text)) {
            VoiceCommand.NEW_LINE -> writeBreak("\n")
            VoiceCommand.NEW_PARAGRAPH -> writeBreak("\n\n")
            VoiceCommand.DELETE_THAT -> deleteLastSentence()
            VoiceCommand.STOP_LISTENING -> {
                ime.voiceConnection.setComposingText("", 1)
                voiceTyping.stop()
            }
            null -> write(separated(text), needsSpaceAfter = true)
        }
    }

    override fun onVoiceLanguageCorrected(language: VoiceLanguage) {
        // What was written so far was heard as the wrong language; the same speech follows in the right one.
        val connection = ime.voiceConnection
        connection.setComposingText("", 1)
        if (writtenLength > 0) connection.deleteTextBeforeCursor(writtenLength)
        writtenLength = 0
        lastSentenceLength = 0
        needsLeadingSpace = neededLeadingSpaceAtStart
        panel?.setLanguage(language)
    }

    private fun write(text: String, needsSpaceAfter: Boolean) {
        ime.voiceConnection.commitText(text, 1)   // replaces the partial
        lastSentenceLength = text.length
        writtenLength += text.length
        needsLeadingSpace = needsSpaceAfter
    }

    private fun writeBreak(lineBreak: String) = write(lineBreak, needsSpaceAfter = false)

    private fun deleteLastSentence() {
        val connection = ime.voiceConnection
        connection.setComposingText("", 1)   // the words "delete that" themselves
        if (lastSentenceLength == 0) return
        connection.deleteTextBeforeCursor(lastSentenceLength)
        writtenLength -= lastSentenceLength
        lastSentenceLength = 0
        val before = connection.getTextBeforeCursor(1, 0)
        needsLeadingSpace = !before.isNullOrEmpty() && !before.last().isWhitespace()
    }

    private fun separated(text: String) = if (needsLeadingSpace) " $text" else text

    /** Covers the keys, below the suggestion strip, with the listening panel. */
    private fun showPanel(language: VoiceLanguage) {
        hidePanel()
        val inputView = ime.voiceInputView as? ViewGroup ?: return
        val keys = ime.voiceKeyboardArea ?: return
        if (keys.height == 0) return
        val colors = Settings.getValues().mColors
        val view = VoicePanelView(
            inputView.context, colors.get(ColorType.MAIN_BACKGROUND), colors.get(ColorType.KEY_TEXT), voiceTyping::stop)
        view.setLanguage(language)
        inputView.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keys.height, Gravity.BOTTOM))
        panel = view
    }

    private fun hidePanel() {
        panel?.let { (it.parent as? ViewGroup)?.removeView(it) }
        panel = null
    }
}
