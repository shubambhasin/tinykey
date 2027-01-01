// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.content.Context
import org.json.JSONArray
import java.io.File

/**
 * A language voice typing can recognize. [code] is what the library takes; several languages share one model file.
 */
enum class VoiceLanguage(val code: String, val modelFile: String) {
    ENGLISH("en", "en-ru-uk.tzf"),
    RUSSIAN("ru", "en-ru-uk.tzf"),
    UKRAINIAN("uk", "en-ru-uk.tzf"),
    HINDI("hi", "hi-mr-ur.tzf"),
    MARATHI("mr", "hi-mr-ur.tzf"),
    URDU("ur", "hi-mr-ur.tzf");

    /** The language's name in itself, as on the space bar: "English", "हिन्दी". */
    val displayName: String
        get() = java.util.Locale(code).let { locale -> locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) } }

    companion object {
        /** The language spoken with a keyboard of this language; English when voice typing has no model for it. */
        fun forKeyboard(keyboardLanguage: String): VoiceLanguage =
            entries.firstOrNull { it.code == keyboardLanguage } ?: ENGLISH

        fun ofCode(code: String): VoiceLanguage? = entries.firstOrNull { it.code == code }
    }
}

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
 * and every call must come from the same thread.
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
    @JvmStatic external fun nativeStartSession(models: Long, languageCode: String): Long
    @JvmStatic external fun nativePush(session: Long, samples: FloatArray, count: Int): ByteArray?
    @JvmStatic external fun nativeFinishSession(session: Long): ByteArray?
    @JvmStatic external fun nativeDiscardSession(session: Long)
    @JvmStatic external fun nativeLoadLanguageId(modelPath: String, voiceDetectorPath: String, threads: Int): Long
    @JvmStatic external fun nativeDetectLanguage(languageId: Long, samples: FloatArray, count: Int, candidateCodes: String): String?

    /** The events in the library's JSON: commits and partials; end-of-turn markers carry no words and are dropped. */
    fun parseEvents(json: ByteArray?): List<VoiceEvent> {
        if (json == null) return emptyList()
        val events = JSONArray(String(json, Charsets.UTF_8))
        return (0 until events.length()).mapNotNull { index ->
            val event = events.getJSONObject(index)
            when (event.getString("type")) {
                "commit" -> VoiceEvent.Commit(words(event.optJSONArray("words")))
                "partial" -> VoiceEvent.Partial(words(event.optJSONArray("open")) + words(event.optJSONArray("tail")))
                else -> null
            }
        }
    }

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

/**
 * The model files. They ship inside the app, but the library reads them from a path, so they are copied to private
 * storage on first use.
 */
class VoiceModelFiles(private val context: Context) {
    fun model(language: VoiceLanguage): File = stored(language.modelFile)
    val voiceDetector: File get() = stored("silero_vad.onnx")
    val languageId: File get() = stored("tinylid.bin")

    private fun stored(name: String): File {
        val folder = File(context.filesDir, "voice").apply { mkdirs() }
        val file = File(folder, name)
        if (file.exists()) return file
        // Copy to a temporary name, so an interrupted copy is never mistaken for the model.
        val partial = File(folder, "$name.part")
        context.assets.open("voice/$name").use { source ->
            partial.outputStream().use { source.copyTo(it) }
        }
        check(partial.renameTo(file)) { "could not store $name" }
        return file
    }
}
