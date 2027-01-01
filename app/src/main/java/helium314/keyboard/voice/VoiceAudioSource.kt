// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import helium314.keyboard.latin.R

/** Where dictation's audio comes from: the microphone, or recorded speech in tests. */
interface VoiceAudioSource {
    /** Whether the app's microphone permission is needed before [open]. */
    val needsMicrophonePermission: Boolean

    fun open()

    /**
     * Fills [chunk] with 16 kHz mono samples and returns how many, waiting until they are there.
     * @throws VoiceInterrupted when the audio has been taken away and dictation cannot go on.
     */
    fun read(chunk: ShortArray): Int

    fun close()
}

/** Dictation cannot go on, for a reason that is not a fault of the app. [message] is a string to show the user. */
class VoiceInterrupted(val messageResource: Int) : Exception()

/**
 * The phone's microphone. It notices the two things that take it away mid-dictation: a phone or internet call, and
 * another app the system lets record instead (during which this app would only get silence).
 */
class MicrophoneSource(context: Context) : VoiceAudioSource {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var recorder: AudioRecord? = null
    @Volatile private var isSilencedBySystem = false
    private var silenceWatcher: AudioManager.AudioRecordingCallback? = null
    private var hasReopened = false

    override val needsMicrophonePermission = true

    override fun open() {
        if (isInCall) throw VoiceInterrupted(R.string.voice_typing_in_call)
        recorder = startedRecorder()
        watchForSilencing()
    }

    override fun read(chunk: ShortArray): Int {
        if (isInCall) throw VoiceInterrupted(R.string.voice_typing_in_call)
        if (isSilencedBySystem) throw VoiceInterrupted(R.string.voice_typing_microphone_taken)
        var count = recorder?.read(chunk, 0, chunk.size) ?: AudioRecord.ERROR_INVALID_OPERATION
        if (count == AudioRecord.ERROR_DEAD_OBJECT && !hasReopened) {
            // The audio service restarted, or the input device went away (a headset was unplugged): the recorder
            // is dead, but a new one on the current device works. Once; a second death is a real failure.
            hasReopened = true
            close()
            recorder = startedRecorder()
            watchForSilencing()
            count = recorder?.read(chunk, 0, chunk.size) ?: AudioRecord.ERROR_INVALID_OPERATION
        }
        check(count >= 0) { "the microphone stopped (code $count)" }
        return count
    }

    override fun close() {
        val current = recorder ?: return
        recorder = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) silenceWatcher?.let(current::unregisterAudioRecordingCallback)
        silenceWatcher = null
        runCatching { current.stop() }
        current.release()
    }

    private val isInCall: Boolean
        get() = audioManager.mode in IN_CALL_MODES

    /** A recorder that is recording; one that cannot be started is released, not leaked. */
    @SuppressLint("MissingPermission")   // VoiceTyping asks for the permission before opening the source
    private fun startedRecorder(): AudioRecord {
        val channel = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val smallest = AudioRecord.getMinBufferSize(TinyAsr.SAMPLE_RATE, channel, encoding)
        // Four seconds of audio (two bytes a sample): nothing is lost while a language check or a model load keeps
        // the recognition thread from reading.
        val buffer = maxOf(smallest, TinyAsr.SAMPLE_RATE * 2 * 4)
        val created = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, TinyAsr.SAMPLE_RATE, channel, encoding, buffer)
        try {
            check(created.state == AudioRecord.STATE_INITIALIZED) { "the microphone is not available" }
            created.startRecording()
        } catch (e: Exception) {
            created.release()
            throw e
        }
        return created
    }

    /** From Android 10 the system says when it feeds this app silence because another app has the microphone. */
    private fun watchForSilencing() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val watcher = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configurations: List<AudioRecordingConfiguration>) {
                isSilencedBySystem = configurations.any { it.isClientSilenced }
            }
        }
        recorder?.registerAudioRecordingCallback(Runnable::run, watcher)
        silenceWatcher = watcher
    }

    private companion object {
        val IN_CALL_MODES = setOf(AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE)
    }
}
