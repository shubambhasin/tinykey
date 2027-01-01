// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** A language voice typing can recognize. Several languages can share one model file. */
data class VoiceLanguage(
    /** What the speech library takes, such as "en" or "zh-Hans". */
    val code: String,
    /** The language's English name, for lists. */
    val label: String,
    val modelFile: String,
) {
    /**
     * The language's name in the language the phone is set to, for lists: "Hindi", "हिन्दी", "ヒンディー語". A variant
     * keeps its English description, as in "Chinese (Simplified)".
     */
    val localizedLabel: String
        get() {
            val baseCode = code.substringBefore('-').substringBefore('_')
            val name = Locale(baseCode).getDisplayLanguage(Locale.getDefault())
            if (name.isEmpty() || name == baseCode) return label   // a language this phone has no name for
            val variant = label.substringAfter(" (", "").removeSuffix(")")
            val capitalized = name.replaceFirstChar { it.titlecase(Locale.getDefault()) }
            return if (variant.isEmpty()) capitalized else "$capitalized ($variant)"
        }

    /** The language's name in itself, as on the space bar: "English", "हिन्दी". */
    val displayName: String
        get() {
            val locale = Locale(code.substringBefore('-').substringBefore('_'))
            return locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }
        }
}

/** A model file as it is downloaded: packed with gzip. */
class VoiceModelDownload(val file: String, val url: String, val packedBytes: Long, val sha256: String)

/**
 * The voice typing languages there are, from assets/voice/catalog.json (built by tools/voice_catalog). English comes
 * inside the app; the others are downloaded when the user asks for them.
 */
class VoiceCatalog(json: String) {
    val languages: List<VoiceLanguage>
    private val downloads: Map<String, VoiceModelDownload>

    init {
        val catalog = JSONObject(json)
        val source = catalog.getString("source")
        val files = catalog.getJSONObject("files")
        downloads = files.keys().asSequence().associateWith { file ->
            val packed = files.getJSONObject(file)
            VoiceModelDownload(file, "$source$file.gz", packed.getLong("bytes"), packed.getString("sha256"))
        }
        val list = catalog.getJSONArray("languages")
        languages = (0 until list.length()).map { index ->
            val language = list.getJSONObject(index)
            VoiceLanguage(language.getString("code"), language.getString("label"), language.getString("file"))
        }
    }

    val english: VoiceLanguage get() = ofCode("en") ?: languages.first()

    fun ofCode(code: String): VoiceLanguage? = languages.firstOrNull { it.code == code }

    fun download(language: VoiceLanguage): VoiceModelDownload = downloads.getValue(language.modelFile)

    /** The model file whose packed form has this SHA-256, if it is one of the catalog's. */
    fun downloadWithChecksum(sha256: String): VoiceModelDownload? = downloads.values.firstOrNull { it.sha256 == sha256 }

    /** The language to dictate in when a keyboard of [keyboard]'s language is up; null if there is no model for it. */
    fun forKeyboard(keyboard: Locale): VoiceLanguage? {
        // Android still reports the old codes for Hebrew and Indonesian.
        val language = when (keyboard.language) {
            "iw" -> "he"
            "in" -> "id"
            "nb", "no" -> return ofCode("no-Bokmål")
            "nn" -> return ofCode("no-Nynorsk")
            else -> keyboard.language
        }
        if (language == "zh" && keyboard.script.isEmpty()) {
            return ofCode(if (keyboard.country in TRADITIONAL_CHINESE_REGIONS) "zh-Hant" else "zh-Hans")
        }
        return listOf("$language-${keyboard.script}", "$language-${keyboard.country}", language).firstNotNullOfOrNull(::ofCode)
            // a language the models have only in variants: its first one, as the library itself would pick
            ?: languages.firstOrNull { it.code.startsWith("$language-") || it.code.startsWith("${language}_") }
    }

    companion object {
        private val TRADITIONAL_CHINESE_REGIONS = setOf("TW", "HK", "MO")
        private var shared: VoiceCatalog? = null

        fun get(context: Context): VoiceCatalog = shared ?: VoiceCatalog(
            context.assets.open("voice/catalog.json").bufferedReader().use { it.readText() }
        ).also { shared = it }
    }
}

/**
 * The model files on this phone. The library reads them from a path, so the ones that come inside the app are copied
 * to private storage on first use; downloaded ones are put there by [VoiceModelDownloads].
 */
class VoiceModelFiles(private val context: Context) {
    private val folder: File get() = File(context.filesDir, "voice").apply { mkdirs() }
    private val bundled: Set<String> by lazy { context.assets.list("voice").orEmpty().toSet() }

    val voiceDetector: File get() = required("silero_vad.onnx")
    val languageId: File get() = required("tinylid.bin")

    fun model(language: VoiceLanguage): File = required(language.modelFile)

    /** Whether [language] can be dictated in right now, without a download. */
    fun isInstalled(language: VoiceLanguage): Boolean =
        language.modelFile in bundled || File(folder, language.modelFile).exists()

    /** Whether [language] comes inside the app, so that it cannot be removed. */
    fun isBundled(language: VoiceLanguage): Boolean = language.modelFile in bundled

    /** Where a download of [file] is put once it is complete and verified. */
    fun destination(file: String): File = File(folder, file)

    fun delete(language: VoiceLanguage) {
        File(folder, language.modelFile).delete()
    }

    private fun required(name: String): File {
        val file = File(folder, name)
        if (file.exists()) return file
        check(name in bundled) { "$name is not on this phone" }
        // Copy to a temporary name, so an interrupted copy is never mistaken for the model.
        val partial = File(folder, "$name.part")
        context.assets.open("voice/$name").use { source ->
            partial.outputStream().use { source.copyTo(it) }
        }
        check(partial.renameTo(file)) { "could not store $name" }
        return file
    }
}
