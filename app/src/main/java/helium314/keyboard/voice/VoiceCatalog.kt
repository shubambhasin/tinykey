// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.content.Context
import org.tinykey.speech.CatalogLanguage
import org.tinykey.speech.LanguageCatalog
import org.tinykey.speech.LanguageStore
import org.tinykey.speech.SpeechLanguage
import java.io.File
import java.util.Locale

// Speech recognition, the language catalog and the model downloads come from the TinyKey Speech library
// (https://github.com/shubambhasin/tinykey-speech, Apache-2.0), which was taken out of this keyboard. The classes
// in this file give its types the names the keyboard's code uses.

/** A language voice typing can recognize. Several languages can share one model file. */
typealias VoiceLanguage = CatalogLanguage

/** The language's name in the language the phone is set to, for lists: "Hindi", "हिन्दी", "ヒンディー語". */
val VoiceLanguage.localizedLabel: String get() = name

/** The language's name in itself, as on the space bar: "English", "हिन्दी". */
val VoiceLanguage.displayName: String get() = nativeName

/** The language's English name. */
val VoiceLanguage.label: String get() = englishName

/**
 * The voice typing languages there are. English, Russian and Ukrainian come inside the app; the others are
 * downloaded when the user asks for them.
 */
class VoiceCatalog private constructor(private val catalog: LanguageCatalog) {
    val languages: List<VoiceLanguage> get() = catalog.languages

    val english: VoiceLanguage get() = ofCode("en") ?: languages.first()

    fun ofCode(code: String): VoiceLanguage? = catalog.language(code)

    /** The language to dictate in when a keyboard of [keyboard]'s language is up; null if there is no model for it. */
    fun forKeyboard(keyboard: Locale): VoiceLanguage? = catalog.forLocale(keyboard)

    companion object {
        private var shared: VoiceCatalog? = null

        fun get(context: Context): VoiceCatalog = shared ?: VoiceCatalog(LanguageCatalog.get(context)).also { shared = it }
    }
}

/**
 * The model files on this phone: the one that comes inside the app (assets/voice) and the downloaded ones, which
 * the library keeps in its own folder.
 */
class VoiceModelFiles(context: Context) {
    private val context = context.applicationContext
    internal val store: LanguageStore

    init {
        moveModelsOfEarlierVersions(this.context)
        store = LanguageStore(this.context, BUNDLED_FOLDER)
    }

    /** Whether [language] can be dictated in right now, without a download. */
    fun isInstalled(language: VoiceLanguage): Boolean = store.isOnDevice(language)

    /** Whether [language] comes inside the app, so that it cannot be removed. */
    fun isBundled(language: VoiceLanguage): Boolean = store.isBundled(language)

    /** [language] as the library's dictation takes it; null while it is not on the phone. */
    fun speechLanguage(language: VoiceLanguage): SpeechLanguage? = store.speechLanguage(language)

    fun delete(language: VoiceLanguage) = store.delete(language)

    private companion object {
        const val BUNDLED_FOLDER = "voice"

        /**
         * Up to version 0.5.11 the keyboard kept its models in files/voice: the downloaded ones, and copies of the
         * files that come inside the app. The library keeps downloads in files/tinykey-speech/models and makes its
         * own copies, so the downloads are moved there (they were verified when they were downloaded) and the rest
         * of the old folder is removed.
         */
        @Synchronized fun moveModelsOfEarlierVersions(context: Context) {
            val old = File(context.filesDir, "voice")
            if (!old.exists()) return
            val bundled = context.assets.list(BUNDLED_FOLDER).orEmpty().toSet()
            val target = File(context.filesDir, "tinykey-speech/models").apply { mkdirs() }
            for (file in old.listFiles().orEmpty()) {
                if (file.name.endsWith(".tzf") && file.name !in bundled) file.renameTo(File(target, file.name))
            }
            old.deleteRecursively()
        }
    }
}
