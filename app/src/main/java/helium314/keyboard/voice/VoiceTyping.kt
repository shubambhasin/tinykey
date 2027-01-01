// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.core.content.ContextCompat
import helium314.keyboard.latin.R
import helium314.keyboard.latin.define.CrashReports
import helium314.keyboard.latin.utils.Log
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Dictation inside the keyboard: listens to the microphone, recognizes speech on the device and hands the text to
 * [Listener]. The sentence being spoken arrives as a partial that keeps changing, then as final text.
 *
 * Dictation ends when [stop] is called, or by itself after a stretch of silence.
 */
class VoiceTyping(
    private val context: Context,
    private val listener: Listener,
    /** Makes the audio source of one dictation; tests pass recorded speech. */
    private val audioSource: () -> VoiceAudioSource = { MicrophoneSource(context) },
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

    private val mainThread = Handler(Looper.getMainLooper())
    private val stopRequested = AtomicBoolean(false)
    /** Set when the dictation's text field has gone: nothing more of this dictation may be written. */
    private val abandoned = AtomicBoolean(false)
    private var worker: Thread? = null

    val isListening: Boolean get() = worker != null

    /**
     * Starts dictation in [language]. When [alternatives] is not empty, the first seconds of speech are checked
     * against them too, and dictation switches language if the speaker is clearly using one of those.
     */
    fun start(language: VoiceLanguage, alternatives: List<VoiceLanguage>) {
        if (isListening) return
        if (!TinyAsr.isAvailable) return showMessage(R.string.voice_typing_unsupported)
        val audio = audioSource()
        val isAllowed = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (audio.needsMicrophonePermission && !isAllowed) {
            // A keyboard cannot show the system's permission dialog itself; an activity of the app does.
            context.startActivity(Intent(context, VoicePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        stopRequested.set(false)
        abandoned.set(false)
        worker = thread(name = "VoiceTyping") {
            // One dictation at a time for the whole app: the models below are shared, and a keyboard service that
            // was just recreated could otherwise start a second worker while the first is still winding down.
            synchronized(ENGINE) { listenAndRecognize(audio, language, alternatives) }
        }
        listener.onVoiceTypingChanged(true, language)
    }

    /** Asks dictation to end; the words still being recognized arrive before [Listener.onVoiceTypingChanged]. */
    fun stop() {
        stopRequested.set(true)
    }

    /**
     * Ends dictation because its text field is gone (the user moved to another field or app). Words not yet
     * delivered are dropped: they belong to the old field and must not be written into whatever has focus now.
     */
    fun abandon() {
        abandoned.set(true)
        stopRequested.set(true)
    }

    private fun listenAndRecognize(audio: VoiceAudioSource, startLanguage: VoiceLanguage, alternatives: List<VoiceLanguage>) {
        var session = 0L
        var language = startLanguage
        try {
            // Before anything else on this thread: the library's own threads inherit its cores.
            val threads = TinyAsr.nativePinToBigCores().coerceIn(1, 4)
            session = TinyAsr.nativeStartSession(loadedModels(language, threads), language.code, BEAM, LOW_CPU)
            audio.open()

            val check = if (alternatives.isEmpty()) null else LanguageCheck(listOf(language) + alternatives, threads)
            val chunk = ShortArray(TinyAsr.SAMPLE_RATE / 10)   // 100 ms
            val samples = FloatArray(chunk.size)
            var lastSpeechAt = SystemClock.elapsedRealtime()
            var hasSpoken = false
            while (!stopRequested.get()) {
                val count = audio.read(chunk)
                var peak = 0f
                for (i in 0 until count) {
                    samples[i] = chunk[i] / 32768f
                    peak = maxOf(peak, kotlin.math.abs(samples[i]))
                }
                mainThread.post { listener.onVoiceLevel(peak) }

                val pushStarted = SystemClock.elapsedRealtime()
                val events = TinyAsr.parseEvents(TinyAsr.nativePush(session, samples, count))
                logIfSlow("recognizing 100 ms of audio", pushStarted)
                if (events.any { it.hasWords }) {
                    lastSpeechAt = SystemClock.elapsedRealtime()
                    hasSpoken = true
                }
                deliver(events)

                val checkStarted = SystemClock.elapsedRealtime()
                val corrected = if (check != null && !check.isSettled) check.hear(samples, count, language) else null
                logIfSlow("the language check", checkStarted)
                if (corrected != null && check != null) {
                    // Start over in the right language and let it hear everything said so far.
                    TinyAsr.nativeDiscardSession(session)
                    session = 0L
                    language = corrected
                    mainThread.post { if (!abandoned.get()) listener.onVoiceLanguageCorrected(corrected) }
                    session = TinyAsr.nativeStartSession(loadedModels(language, threads), language.code, BEAM, LOW_CPU)
                    deliver(TinyAsr.parseEvents(TinyAsr.nativePush(session, check.heard, check.heardCount)))
                    lastSpeechAt = SystemClock.elapsedRealtime()
                }

                val quietFor = SystemClock.elapsedRealtime() - lastSpeechAt
                if (quietFor > (if (hasSpoken) STOP_AFTER_SPEECH_MS else STOP_WITHOUT_SPEECH_MS)) break
            }
        } catch (e: VoiceInterrupted) {
            // A call, or another app taking the microphone: say why dictation ended; nothing is wrong.
            mainThread.post { showMessage(e.messageResource) }
        } catch (e: Exception) {
            Log.e(TAG, "voice typing failed", e)
            // Kept on the phone; the app's settings offer to share it (it never sends one itself).
            CrashReports.write(context, "Voice typing failed", e)
            mainThread.post { showMessage(R.string.voice_typing_failed) }
        } finally {
            runCatching { audio.close() }
            // Nothing here may stop the post below from running, or the keyboard would stay in "listening".
            val finished = session
            runCatching {
                if (finished != 0L && abandoned.get()) TinyAsr.nativeDiscardSession(finished)
                else if (finished != 0L) deliver(TinyAsr.parseEvents(TinyAsr.nativeFinishSession(finished)))
            }
            val endedIn = language
            mainThread.post {
                worker = null
                if (!abandoned.get()) listener.onVoicePartial("", joinsPrevious = false)
                listener.onVoiceTypingChanged(false, endedIn)
            }
        }
    }

    private fun deliver(events: List<VoiceEvent>) {
        if (events.isEmpty()) return
        mainThread.post {
            if (abandoned.get()) return@post   // checked here, on the thread that writes, so nothing slips through
            for (event in events) {
                when (event) {
                    is VoiceEvent.Commit -> listener.onVoiceCommit(TinyAsr.textOf(event.words), TinyAsr.joinsPrevious(event.words))
                    is VoiceEvent.Partial -> listener.onVoicePartial(TinyAsr.textOf(event.words), TinyAsr.joinsPrevious(event.words))
                }
            }
        }
    }

    private val VoiceEvent.hasWords: Boolean
        get() = when (this) {
            is VoiceEvent.Commit -> words.isNotEmpty()
            is VoiceEvent.Partial -> words.isNotEmpty()
        }

    /**
     * Works out, from the first seconds of a dictation, whether the speaker is using another of [candidates] than the
     * language dictation started in. It keeps what was heard so that a corrected session can hear it again.
     */
    private inner class LanguageCheck(private val candidates: List<VoiceLanguage>, private val threads: Int) {
        val heard = FloatArray(GIVE_UP_AFTER)
        var heardCount = 0
            private set
        var isSettled = false
            private set
        private var askAt = FIRST_ASK

        /** Adds audio; returns the language to switch to when that has just become clear, else null. */
        fun hear(samples: FloatArray, count: Int, current: VoiceLanguage): VoiceLanguage? {
            val kept = minOf(count, heard.size - heardCount)
            System.arraycopy(samples, 0, heard, heardCount, kept)
            heardCount += kept
            if (heardCount < askAt) return null

            val isLastTry = heardCount >= heard.size
            val answer = detect()   // null while there is no speech yet
            val isSure = answer != null && answer.second >= SURE
            if (isSure || isLastTry) isSettled = true else askAt = heardCount + ASK_AGAIN
            return answer?.first?.takeIf { isSure && it != current }
        }

        private fun detect(): Pair<VoiceLanguage, Float>? {
            val files = VoiceModelFiles(context)
            if (languageId == 0L) {
                languageId = TinyAsr.nativeLoadLanguageId(files.languageId.path, files.voiceDetector.path, threads)
            }
            if (languageId == 0L) return null
            val codes = candidates.joinToString(",") { it.code }
            val answer = TinyAsr.nativeDetectLanguage(languageId, heard, heardCount, codes) ?: return null
            val (code, confidence) = answer.split(' ')
            return candidates.firstOrNull { it.code == code }?.let { it to confidence.toFloat() }
        }
    }

    /** Notes a step that held recognition up. Only what took how long: never anything that was said. */
    private fun logIfSlow(step: String, startedAt: Long) {
        val took = SystemClock.elapsedRealtime() - startedAt
        if (took >= SLOW_STEP_MS) Log.w(TAG, "$step took $took ms")
    }

    private fun showMessage(text: Int) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }

    private fun loadedModels(language: VoiceLanguage, threads: Int): Long {
        if (models != 0L && modelsFile != language.modelFile) {
            TinyAsr.nativeFree(models)
            models = 0L
        }
        if (models == 0L) {
            val files = VoiceModelFiles(context)
            models = TinyAsr.nativeLoad(files.model(language).path, files.voiceDetector.path, threads)
            modelsFile = language.modelFile
        }
        return models
    }

    companion object {
        private const val TAG = "VoiceTyping"
        private val ENGINE = Any()

        // Dictation ends by itself: sooner once something was said (the speaker has finished), later when nothing
        // was (they may still be thinking).
        // While a sentence is spoken the library reads all of it again every 0.3 s, which takes longer the longer the
        // sentence gets; on a mid-range phone a long sentence then falls behind the speaker and the text stalls until
        // the next pause. Its low-CPU mode does this half as often (measured: about half the work), so live text
        // comes every 0.6 s. The beam stays at the library's default: a narrower one saves less and costs accuracy.
        private const val BEAM = 0
        private const val LOW_CPU = true
        // A step that takes this long for 100 ms of audio is worth a line in the log.
        private const val SLOW_STEP_MS = 300L

        private const val STOP_AFTER_SPEECH_MS = 5_000L
        private const val STOP_WITHOUT_SPEECH_MS = 8_000L

        // The language check: first after 2.5 s of audio, then every 1.5 s until it is sure or 12 s have passed.
        private const val FIRST_ASK = TinyAsr.SAMPLE_RATE * 5 / 2
        private const val ASK_AGAIN = TinyAsr.SAMPLE_RATE * 3 / 2
        private const val GIVE_UP_AFTER = TinyAsr.SAMPLE_RATE * 12
        private const val SURE = 0.7f

        // Loading takes about a second, so the last model used stays in memory between dictations; only one,
        // as each takes about 100 MB. Only the worker thread touches these, and there is never more than one worker.
        private var models = 0L
        private var modelsFile = ""
        private var languageId = 0L
    }
}
