// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.tinykey.speech.DownloadListener
import org.tinykey.speech.LanguageDownload

/**
 * Downloads voice typing models, through the TinyKey Speech library. This is the only use the app makes of the
 * network, and it only ever fetches the model files named in the catalog: nothing about the user or what they type
 * or say is sent. The user can switch it off ([setInternetAllowed]), and one build of the app has no internet
 * permission at all.
 *
 * The library keeps a download only if its size and SHA-256 are the ones its catalog gives, so a damaged or
 * substituted file is never used.
 */
object VoiceModelDownloads {
    sealed interface State {
        /** [progress] is 0...1. */
        class Running(val progress: Float) : State
        object Failed : State
    }

    private const val PREF_INTERNET_ALLOWED = "voice_internet_allowed"
    private val running = MutableStateFlow<Map<String, State>>(emptyMap())
    private val downloads = HashMap<String, LanguageDownload>()   // main thread only

    /** The downloads in progress or just failed, by model file. A file that finished is simply no longer here. */
    val states: StateFlow<Map<String, State>> get() = running

    /** False in the build without the internet permission, where Android itself blocks every connection. */
    fun hasInternetPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED

    /**
     * The user's switch for the app's only use of the network. Off means no connection is ever opened; downloads
     * in progress are dropped.
     */
    fun isInternetAllowed(context: Context): Boolean =
        hasInternetPermission(context) && context.prefs().getBoolean(PREF_INTERNET_ALLOWED, true)

    fun setInternetAllowed(context: Context, allowed: Boolean) {
        context.prefs().edit().putBoolean(PREF_INTERNET_ALLOWED, allowed).apply()
        if (!allowed) downloads.keys.toList().forEach(::cancel)
    }

    /** Starts downloading the model of [language]. Call it on the main thread. */
    fun start(context: Context, language: VoiceLanguage) {
        if (!isInternetAllowed(context)) return
        val file = language.modelFile
        if (running.value[file] is State.Running) return
        setState(file, State.Running(0f))
        downloads[file] = VoiceModelFiles(context).store.download(language, object : DownloadListener {
            override fun onProgress(fraction: Float) = setState(file, State.Running(fraction))

            override fun onDone() = ended(null)

            override fun onFailed(error: Exception) = ended(State.Failed)

            override fun onCancelled() = ended(null)

            private fun ended(state: State?) {
                downloads.remove(file)
                setState(file, state)
            }
        })
    }

    fun cancel(file: String) {
        downloads[file]?.cancel()
    }

    /** Forgets a failed download, so that it is offered again. */
    fun dismiss(file: String) = setState(file, null)

    /**
     * Adds a language from a packed model file the user picked (a `.tzf.gz` from the TinyASR repository), for the
     * build without internet access. The file is accepted only if it is, byte for byte, one the catalog lists.
     * Returns the model file it installed, or null if the file is not one of them. Reads the whole file: call it
     * off the main thread.
     */
    fun importFile(context: Context, packedFile: Uri): String? =
        VoiceModelFiles(context).store.importPacked(packedFile).firstOrNull()?.modelFile

    private fun setState(file: String, state: State?) {
        running.update { if (state == null) it - file else it + (file to state) }
    }
}
