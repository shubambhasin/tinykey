// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import org.json.JSONArray
import org.json.JSONException

/** One recognized word. [joinsPrevious] is true when it is written without a space before it. */
class VoiceWord(val text: String, val joinsPrevious: Boolean)

/** What the recognizer reports after a piece of audio. */
sealed interface VoiceEvent {
    /** Final words, to append to the text. */
    class Commit(val words: List<VoiceWord>) : VoiceEvent

    /** The words of the sentence being spoken; they replace the previous partial and may still change. */
    class Partial(val words: List<VoiceWord>) : VoiceEvent
}

/**
 * The tinyasr speech recognition library (on-device, no network). One loaded model serves one session at a time,
 * and a session is used by one thread at a time (sessions of the same model may run on different threads).
 */
object TinyAsr {
    const val SAMPLE_RATE = 16000

    /** False on 32-bit devices, for which the library is not built. */
    val isAvailable: Boolean = try {
        System.loadLibrary("jni_voice")
        true
    } catch (e: UnsatisfiedLinkError) {
        false
    }

    @JvmStatic external fun nativePinToBigCores(): Int
    @JvmStatic external fun nativeLoad(modelPath: String, voiceDetectorPath: String, threads: Int): Long
    @JvmStatic external fun nativeFree(models: Long)
    @JvmStatic external fun nativeStartSession(models: Long, languageCode: String, beam: Int, lowCpu: Boolean): Long
    @JvmStatic external fun nativePush(session: Long, samples: FloatArray, count: Int): ByteArray?
    @JvmStatic external fun nativeFinishSession(session: Long): ByteArray?
    @JvmStatic external fun nativeDiscardSession(session: Long)
    @JvmStatic external fun nativeLoadLanguageId(modelPath: String, voiceDetectorPath: String, threads: Int): Long
    @JvmStatic external fun nativeDetectLanguage(languageId: Long, samples: FloatArray, count: Int, candidateCodes: String): String?

    /** The events in the library's JSON: commits and partials; end-of-turn markers carry no words and are dropped. */
    fun parseEvents(json: ByteArray?): List<VoiceEvent> {
        if (json == null) return emptyList()
        try {
            val events = JSONArray(String(json, Charsets.UTF_8))
            return (0 until events.length()).mapNotNull { index ->
                val event = events.getJSONObject(index)
                when (event.getString("type")) {
                    "commit" -> VoiceEvent.Commit(words(event.optJSONArray("words")))
                    "partial" -> VoiceEvent.Partial(words(event.optJSONArray("open")) + words(event.optJSONArray("tail")))
                    else -> null
                }
            }
        } catch (e: JSONException) {
            // The parser's own message quotes the JSON, which is what was said. It must not reach a log or a
            // report file, so the error is replaced by one that says nothing.
            throw IllegalStateException("the speech library returned events that could not be read")
        }
    }

    /** Whether the text of [words] continues what came before it without a space. */
    fun joinsPrevious(words: List<VoiceWord>): Boolean = words.firstOrNull { it.text.isNotBlank() }?.joinsPrevious == true

    private fun words(array: JSONArray?): List<VoiceWord> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { index ->
            val word = array.getJSONObject(index)
            VoiceWord(word.getString("text"), word.optBoolean("join", false))
        }
    }

    /** The words as text: a space before each word unless it joins the one before. */
    fun textOf(words: List<VoiceWord>): String {
        val text = StringBuilder()
        for (word in words) {
            if (word.text.isBlank()) continue   // paragraph marks, which this keyboard does not use
            if (text.isNotEmpty() && !word.joinsPrevious) text.append(' ')
            text.append(word.text)
        }
        return text.toString()
    }
}
