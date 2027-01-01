// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.core.content.ContextCompat
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.Log
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Dictation inside the keyboard: listens to the microphone, recognizes speech on the device and hands the text to
 * [Listener]. The sentence being spoken arrives as a partial that keeps changing, then as final text.
 *
 * Dictation ends when [stop] is called, or by itself after a stretch of silence.
 */
class VoiceTyping(private val context: Context, private val listener: Listener) {

    /** Called on the main thread. */
    interface Listener {
        /** Dictation started in [language], or ended. */
        fun onVoiceTypingChanged(isListening: Boolean, language: VoiceLanguage)

        /** How loud the latest piece of audio was (its peak, 0...1), about ten times a second while listening. */
        fun onVoiceLevel(peak: Float)

        /** The sentence being spoken so far; replaces the previous partial. Empty when there is none. */
        fun onVoicePartial(text: String)

        /** Final text, which replaces the current partial. */
        fun onVoiceCommit(text: String)

        /**
         * The speech turned out to be in [language], not the one dictation started in: everything written since
         * dictation started is wrong and has to be removed. The same speech follows again, in [language].
         */
        fun onVoiceLanguageCorrected(language: VoiceLanguage)
    }

    private val mainThread = Handler(Looper.getMainLooper())
    private val stopRequested = AtomicBoolean(false)
    private var worker: Thread? = null

    val isListening: Boolean get() = worker != null

    /**
     * Starts dictation in [language]. When [alternatives] is not empty, the first seconds of speech are checked
     * against them too, and dictation switches language if the speaker is clearly using one of those.
     */
    fun start(language: VoiceLanguage, alternatives: List<VoiceLanguage>) {
        if (isListening) return
        if (!TinyAsr.isAvailable) return showMessage(R.string.voice_typing_unsupported)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            // A keyboard cannot show the system's permission dialog itself; an activity of the app does.
            context.startActivity(Intent(context, VoicePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        stopRequested.set(false)
        worker = thread(name = "VoiceTyping") { listenAndRecognize(language, alternatives) }
        listener.onVoiceTypingChanged(true, language)
    }

    /** Asks dictation to end; the words still being recognized arrive before [Listener.onVoiceTypingChanged]. */
    fun stop() {
        stopRequested.set(true)
    }

    private fun listenAndRecognize(startLanguage: VoiceLanguage, alternatives: List<VoiceLanguage>) {
        var recorder: AudioRecord? = null
        var session = 0L
        var language = startLanguage
        try {
            // Before anything else on this thread: the library's own threads inherit its cores.
            val threads = TinyAsr.nativePinToBigCores().coerceIn(1, 4)
            session = TinyAsr.nativeStartSession(loadedModels(language, threads), language.code)
            recorder = openMicrophone()
            recorder.startRecording()

            val check = if (alternatives.isEmpty()) null else LanguageCheck(listOf(language) + alternatives, threads)
            val chunk = ShortArray(TinyAsr.SAMPLE_RATE / 10)   // 100 ms
            val samples = FloatArray(chunk.size)
            var lastSpeechAt = SystemClock.elapsedRealtime()
            var hasSpoken = false
            while (!stopRequested.get()) {
                val count = recorder.read(chunk, 0, chunk.size)
                if (count < 0) error("the microphone stopped (code $count)")
                var peak = 0f
                for (i in 0 until count) {
                    samples[i] = chunk[i] / 32768f
                    peak = maxOf(peak, kotlin.math.abs(samples[i]))
                }
                mainThread.post { listener.onVoiceLevel(peak) }

                val events = TinyAsr.parseEvents(TinyAsr.nativePush(session, samples, count))
                if (events.any { it.hasWords }) {
                    lastSpeechAt = SystemClock.elapsedRealtime()
                    hasSpoken = true
                }
                deliver(events)

                val corrected = if (check != null && !check.isSettled) check.hear(samples, count, language) else null
                if (corrected != null && check != null) {
                    // Start over in the right language and let it hear everything said so far.
                    TinyAsr.nativeDiscardSession(session)
                    session = 0L
                    language = corrected
                    mainThread.post { listener.onVoiceLanguageCorrected(corrected) }
                    session = TinyAsr.nativeStartSession(loadedModels(language, threads), language.code)
                    deliver(TinyAsr.parseEvents(TinyAsr.nativePush(session, check.heard, check.heardCount)))
                    lastSpeechAt = SystemClock.elapsedRealtime()
                }

                val quietFor = SystemClock.elapsedRealtime() - lastSpeechAt
                if (quietFor > (if (hasSpoken) STOP_AFTER_SPEECH_MS else STOP_WITHOUT_SPEECH_MS)) break
            }
        } catch (e: Exception) {
            Log.e(TAG, "voice typing failed", e)
            mainThread.post { showMessage(R.string.voice_typing_failed) }
        } finally {
            recorder?.let {
                runCatching { it.stop() }
                it.release()
            }
            if (session != 0L) deliver(TinyAsr.parseEvents(TinyAsr.nativeFinishSession(session)))
            val endedIn = language
            mainThread.post {
                worker = null
                listener.onVoicePartial("")
                listener.onVoiceTypingChanged(false, endedIn)
            }
        }
    }

    private fun deliver(events: List<VoiceEvent>) {
        if (events.isEmpty()) return
        mainThread.post {
            for (event in events) {
                when (event) {
                    is VoiceEvent.Commit -> listener.onVoiceCommit(TinyAsr.textOf(event.words))
                    is VoiceEvent.Partial -> listener.onVoicePartial(TinyAsr.textOf(event.words))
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
            return VoiceLanguage.ofCode(code)?.let { it to confidence.toFloat() }
        }
    }

    @SuppressLint("MissingPermission")   // checked in start()
    private fun openMicrophone(): AudioRecord {
        val channel = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val smallest = AudioRecord.getMinBufferSize(TinyAsr.SAMPLE_RATE, channel, encoding)
        // Four seconds of audio (two bytes a sample): nothing is lost while a language check or a model load keeps
        // this thread from reading.
        val buffer = maxOf(smallest, TinyAsr.SAMPLE_RATE * 2 * 4)
        val recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, TinyAsr.SAMPLE_RATE, channel, encoding, buffer)
        check(recorder.state == AudioRecord.STATE_INITIALIZED) { "the microphone is not available" }
        return recorder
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

        // Dictation ends by itself: sooner once something was said (the speaker has finished), later when nothing
        // was (they may still be thinking).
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
