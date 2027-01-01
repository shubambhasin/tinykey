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
    /** Everything this dictation has written, and the last sentence of it: what the commands may remove. */
    private val written = StringBuilder()
    private var lastSentence = ""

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

    /**
     * The text field dictation was writing into is gone (another field or app has focus). Dictation ends and
     * whatever it had not written yet is dropped, so that it cannot land in the new field: a password, say.
     */
    fun abandon() {
        isAbandoned = true
        voiceTyping.abandon()
        hidePanel()
    }

    /** The keyboard's view was rebuilt (rotation, theme change): the panel on the old view is gone with it. */
    fun onKeyboardViewReplaced() {
        hidePanel()
        voiceTyping.stop()
    }

    private var isAbandoned = false

    override fun onVoiceTypingChanged(isListening: Boolean, language: VoiceLanguage) {
        if (isListening) {
            isAbandoned = false
            val before = ime.voiceConnection.getTextBeforeCursor(1, 0)
            needsLeadingSpace = !before.isNullOrEmpty() && !before.last().isWhitespace()
            neededLeadingSpaceAtStart = needsLeadingSpace
            written.setLength(0)
            lastSentence = ""
            showPanel(language)
        } else {
            // After a change of field the composing text is the new field's business, not dictation's.
            if (!isAbandoned) ime.voiceConnection.finishComposingText()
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

    override fun onVoicePartial(text: String, joinsPrevious: Boolean) {
        ime.voiceConnection.setComposingText(if (text.isEmpty()) "" else separated(text, joinsPrevious), 1)
    }

    override fun onVoiceCommit(text: String, joinsPrevious: Boolean) {
        if (text.isEmpty()) return
        when (VoiceCommand.of(text)) {
            VoiceCommand.NEW_LINE -> write("\n", needsSpaceAfter = false)
            VoiceCommand.NEW_PARAGRAPH -> write("\n\n", needsSpaceAfter = false)
            VoiceCommand.DELETE_THAT -> deleteLastSentence()
            VoiceCommand.STOP_LISTENING -> {
                ime.voiceConnection.setComposingText("", 1)
                voiceTyping.stop()
            }
            null -> write(separated(text, joinsPrevious), needsSpaceAfter = true)
        }
    }

    override fun onVoiceLanguageCorrected(language: VoiceLanguage) {
        // What was written so far was heard as the wrong language; the same speech follows in the right one.
        ime.voiceConnection.setComposingText("", 1)
        if (removeIfStillThere(written.toString())) needsLeadingSpace = neededLeadingSpaceAtStart
        written.setLength(0)
        lastSentence = ""
        panel?.setLanguage(language)
    }

    private fun write(text: String, needsSpaceAfter: Boolean) {
        ime.voiceConnection.commitText(text, 1)   // replaces the partial
        lastSentence = text
        written.append(text)
        needsLeadingSpace = needsSpaceAfter
    }

    private fun deleteLastSentence() {
        val connection = ime.voiceConnection
        connection.setComposingText("", 1)   // the words "delete that" themselves
        if (removeIfStillThere(lastSentence)) {
            written.setLength(written.length - lastSentence.length)
            val before = connection.getTextBeforeCursor(1, 0)
            needsLeadingSpace = !before.isNullOrEmpty() && !before.last().isWhitespace()
        }
        lastSentence = ""
    }

    /**
     * Deletes [text] from before the cursor, but only if that is what is there. If the user has moved the cursor
     * or edited since, or the field shortened what was written, nothing is deleted: counting characters back from
     * wherever the cursor now is would remove text dictation never wrote.
     */
    private fun removeIfStillThere(text: String): Boolean {
        if (text.isEmpty()) return false
        val connection = ime.voiceConnection
        if (connection.getTextBeforeCursor(text.length, 0)?.toString() != text) return false
        connection.deleteTextBeforeCursor(text.length)
        return true
    }

    private fun separated(text: String, joinsPrevious: Boolean) = if (needsLeadingSpace && !joinsPrevious) " $text" else text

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
