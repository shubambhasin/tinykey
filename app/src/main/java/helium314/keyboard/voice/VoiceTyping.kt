// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.content.Context
import android.content.Intent
import android.widget.Toast
import helium314.keyboard.latin.R
import helium314.keyboard.latin.define.CrashReports
import org.tinykey.speech.AudioSource
import org.tinykey.speech.Dictation
import org.tinykey.speech.DictationEnd
import org.tinykey.speech.DictationListener
import org.tinykey.speech.DictationOptions
import org.tinykey.speech.Interruption
import org.tinykey.speech.SpeechLanguage

/**
 * Dictation inside the keyboard: listens to the microphone, recognizes speech on the device and hands the text to
 * [Listener]. The sentence being spoken arrives as a partial that keeps changing, then as final text.
 *
 * The listening and recognizing is the TinyKey Speech library's [Dictation]; this class gives it the keyboard's
 * languages and tells the user, in the keyboard's words, why a dictation ended.
 *
 * Dictation ends when [stop] is called, or by itself after a stretch of silence.
 */
class VoiceTyping(
    private val context: Context,
    private val listener: Listener,
    /** How long a sentence may stay open before it is closed at the next pause; tests pass a short time. */
    closeSentenceAfterMs: Long = DictationOptions().closeSentenceAfterMs,
    /** Makes the audio source of one dictation; tests pass recorded speech. Null: the microphone. */
    audioSource: (() -> AudioSource)? = null,
) {

    /** Called on the main thread. */
    interface Listener {
        /** Dictation started in [language], or ended. */
        fun onVoiceTypingChanged(isListening: Boolean, language: VoiceLanguage)

        /** How loud the latest piece of audio was (its peak, 0...1), about ten times a second while listening. */
        fun onVoiceLevel(peak: Float)

        /**
         * The sentence being spoken so far; replaces the previous partial. Empty when there is none.
         * [joinsPrevious] is true when the text continues what came before without a space (Chinese, Thai).
         */
        fun onVoicePartial(text: String, joinsPrevious: Boolean)

        /** Final text, which replaces the current partial. */
        fun onVoiceCommit(text: String, joinsPrevious: Boolean)

        /**
         * The speech turned out to be in [language], not the one dictation started in: everything written since
         * dictation started is wrong and has to be removed. The same speech follows again, in [language].
         */
        fun onVoiceLanguageCorrected(language: VoiceLanguage)
    }

    private val dictation = Dictation(context, DictationOptions(closeSentenceAfterMs = closeSentenceAfterMs, audioSource = audioSource))

    val isListening: Boolean get() = dictation.isListening

    /**
     * Starts dictation in [language]. When [alternatives] is not empty, the first seconds of speech are checked
     * against them too, and dictation switches language if the speaker is clearly using one of those.
     * Languages whose model is not on the phone are left out; the caller checks [language] first.
     */
    fun start(language: VoiceLanguage, alternatives: List<VoiceLanguage>) {
        if (isListening) return
        val files = VoiceModelFiles(context)
        val speechLanguage = files.speechLanguage(language) ?: return
        val candidates = listOf(language) + alternatives
        dictation.start(speechLanguage, Run(candidates), alternatives.mapNotNull(files::speechLanguage))
    }

    /** Asks dictation to end; the words still being recognized arrive before [Listener.onVoiceTypingChanged]. */
    fun stop() = dictation.stop()

    /**
     * Ends dictation because its text field is gone (the user moved to another field or app). Words not yet
     * delivered are dropped: they belong to the old field and must not be written into whatever has focus now.
     */
    fun abandon() = dictation.cancel()

    /** One dictation: hands what the library reports to the keyboard. [candidates] are the languages it may be in. */
    private inner class Run(private val candidates: List<VoiceLanguage>) : DictationListener {
        private var language = candidates.first()
        private var hasStarted = false

        override fun onStart(language: SpeechLanguage) {
            hasStarted = true
            listener.onVoiceTypingChanged(true, this.language)
        }

        override fun onLevel(peak: Float) = listener.onVoiceLevel(peak)

        override fun onPartial(text: String, joinsPrevious: Boolean) = listener.onVoicePartial(text, joinsPrevious)

        override fun onFinal(text: String, joinsPrevious: Boolean) = listener.onVoiceCommit(text, joinsPrevious)

        override fun onLanguageChanged(language: SpeechLanguage) {
            this.language = candidates.firstOrNull { it.code == language.code } ?: return
            listener.onVoiceLanguageCorrected(this.language)
        }

        override fun onEnd(end: DictationEnd) {
            when (end) {
                // A call, or another app taking the microphone: say why dictation ended; nothing is wrong.
                is DictationEnd.Interrupted -> showMessage(
                    if (end.reason == Interruption.CALL) R.string.voice_typing_in_call else R.string.voice_typing_microphone_taken
                )
                is DictationEnd.Failed -> {
                    // Kept on the phone; the app's settings offer to share it (it never sends one itself).
                    CrashReports.write(context, "Voice typing failed", end.error)
                    showMessage(R.string.voice_typing_failed)
                }
                DictationEnd.Unsupported -> showMessage(R.string.voice_typing_unsupported)
                // A keyboard cannot show the system's permission dialog itself; an activity of the app does.
                DictationEnd.NoMicrophonePermission ->
                    context.startActivity(Intent(context, VoicePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                else -> Unit   // stopped, silence, or abandoned
            }
            if (hasStarted) listener.onVoiceTypingChanged(false, language)
        }
    }

    private fun showMessage(text: Int) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }
}
