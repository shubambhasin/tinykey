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
import android.widget.Toast
import androidx.core.content.ContextCompat
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.Log
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Dictation inside the keyboard: listens to the microphone, recognizes speech on the device and hands the text to
 * [Listener]. The sentence being spoken arrives as a partial that keeps changing, then as final text.
 */
class VoiceTyping(private val context: Context, private val listener: Listener) {

    /** Called on the main thread. */
    interface Listener {
        /** Dictation started or ended. */
        fun onVoiceTypingChanged(isListening: Boolean)

        /** How loud the latest piece of audio was (its peak, 0...1), about ten times a second while listening. */
        fun onVoiceLevel(peak: Float)

        /** The sentence being spoken so far; replaces the previous partial. Empty when there is none. */
        fun onVoicePartial(text: String)

        /** Final text, which replaces the current partial. */
        fun onVoiceCommit(text: String)
    }

    private val mainThread = Handler(Looper.getMainLooper())
    private val stopRequested = AtomicBoolean(false)
    private var worker: Thread? = null

    val isListening: Boolean get() = worker != null

    /** Starts dictation in [language], or stops it when it is running. */
    fun toggle(language: VoiceLanguage) {
        if (isListening) stop() else start(language)
    }

    fun start(language: VoiceLanguage) {
        if (isListening) return
        if (!TinyAsr.isAvailable) return showMessage(R.string.voice_typing_unsupported)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            // A keyboard cannot show the system's permission dialog itself; an activity of the app does.
            context.startActivity(Intent(context, VoicePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        stopRequested.set(false)
        worker = thread(name = "VoiceTyping") { listenAndRecognize(language) }
        listener.onVoiceTypingChanged(true)
    }

    /** Asks dictation to end; the words still being recognized arrive before [Listener.onVoiceTypingChanged]. */
    fun stop() {
        stopRequested.set(true)
    }

    private fun listenAndRecognize(language: VoiceLanguage) {
        var recorder: AudioRecord? = null
        var session = 0L
        try {
            // Before anything else on this thread: the library's own threads inherit its cores.
            val bigCores = TinyAsr.nativePinToBigCores()
            val models = loadedModels(language, threads = bigCores.coerceIn(1, 4))
            session = TinyAsr.nativeStartSession(models, language.code)
            recorder = openMicrophone()
            recorder.startRecording()

            val chunk = ShortArray(TinyAsr.SAMPLE_RATE / 10)   // 100 ms
            val samples = FloatArray(chunk.size)
            while (!stopRequested.get()) {
                val count = recorder.read(chunk, 0, chunk.size)
                if (count < 0) error("the microphone stopped (code $count)")
                var peak = 0f
                for (i in 0 until count) {
                    samples[i] = chunk[i] / 32768f
                    peak = maxOf(peak, kotlin.math.abs(samples[i]))
                }
                mainThread.post { listener.onVoiceLevel(peak) }
                deliver(TinyAsr.parseEvents(TinyAsr.nativePush(session, samples, count)))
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
            mainThread.post {
                worker = null
                listener.onVoicePartial("")
                listener.onVoiceTypingChanged(false)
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

    @SuppressLint("MissingPermission")   // checked in start()
    private fun openMicrophone(): AudioRecord {
        val channel = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val smallest = AudioRecord.getMinBufferSize(TinyAsr.SAMPLE_RATE, channel, encoding)
        val buffer = maxOf(smallest, TinyAsr.SAMPLE_RATE)   // at least half a second, so a busy moment drops nothing
        val recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, TinyAsr.SAMPLE_RATE, channel, encoding, buffer)
        check(recorder.state == AudioRecord.STATE_INITIALIZED) { "the microphone is not available" }
        return recorder
    }

    private fun showMessage(text: Int) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val TAG = "VoiceTyping"

        // Loading takes about a second, so the last model used stays in memory between dictations; only one,
        // as each takes about 100 MB. Only the worker thread touches these, and there is never more than one worker.
        private var models = 0L
        private var modelsFile = ""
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
}
