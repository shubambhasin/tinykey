// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlin.concurrent.thread

/**
 * Downloads voice typing models. This is the only code in the app that uses the network, and it only ever fetches
 * the model files named in the catalog: nothing about the user or what they type or say is sent. The user can
 * switch it off ([setInternetAllowed]), and one build of the app has no internet permission at all.
 *
 * A download is accepted only if its size and SHA-256 are the ones the catalog (inside the signed app) gives, so a
 * damaged or substituted file is never used.
 */
object VoiceModelDownloads {
    sealed interface State {
        /** [progress] is 0...1. */
        class Running(val progress: Float) : State
        object Failed : State
    }

    private const val TAG = "VoiceModelDownloads"
    private const val PREF_INTERNET_ALLOWED = "voice_internet_allowed"
    // No model unpacks to anywhere near this; it bounds what a bad file could write before its checksum fails.
    private const val MAX_UNPACKED_BYTES = 300L * 1024 * 1024
    private val running = MutableStateFlow<Map<String, State>>(emptyMap())
    private val cancelled = HashSet<String>()

    /** The downloads in progress or just failed, by model file. A file that finished is simply no longer here. */
    val states: StateFlow<Map<String, State>> get() = running

    /** False in the build without the internet permission, where Android itself blocks every connection. */
    fun hasInternetPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED

    /**
     * The user's switch for the app's only use of the network. Off means this object never opens a connection;
     * downloads in progress are dropped.
     */
    fun isInternetAllowed(context: Context): Boolean =
        hasInternetPermission(context) && context.prefs().getBoolean(PREF_INTERNET_ALLOWED, true)

    fun setInternetAllowed(context: Context, allowed: Boolean) {
        context.prefs().edit().putBoolean(PREF_INTERNET_ALLOWED, allowed).apply()
        if (!allowed) running.value.keys.forEach(::cancel)
    }

    fun start(context: Context, download: VoiceModelDownload) {
        if (!isInternetAllowed(context)) return
        if (running.value[download.file] is State.Running) return
        synchronized(cancelled) { cancelled.remove(download.file) }
        setState(download.file, State.Running(0f))
        val files = VoiceModelFiles(context.applicationContext)
        thread(name = "VoiceModelDownload") {
            val partial = File(files.destination(download.file).path + ".part")
            try {
                fetch(download, partial)
                check(partial.renameTo(files.destination(download.file))) { "could not store ${download.file}" }
                setState(download.file, null)
            } catch (e: Exception) {
                partial.delete()
                val wasCancelled = synchronized(cancelled) { cancelled.remove(download.file) }
                if (!wasCancelled) Log.e(TAG, "downloading ${download.file} failed", e)
                setState(download.file, if (wasCancelled) null else State.Failed)
            }
        }
    }

    fun cancel(file: String) {
        synchronized(cancelled) { cancelled.add(file) }
    }

    /** Forgets a failed download, so that it is offered again. */
    fun dismiss(file: String) = setState(file, null)

    /** Downloads, unpacks into [unpacked] and verifies. Throws unless every check holds. */
    private fun fetch(download: VoiceModelDownload, unpacked: File) {
        val connection = URL(download.url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            val digest = MessageDigest.getInstance("SHA-256")
            val counted = CountingStream(DigestInputStream(connection.inputStream, digest)) { received ->
                if (synchronized(cancelled) { download.file in cancelled }) throw IOException("cancelled")
                if (received > download.packedBytes) throw IOException("more data than the file should have")
                setState(download.file, State.Running((received.toFloat() / download.packedBytes).coerceAtMost(1f)))
            }
            counted.use { packed -> unpackBounded(packed, unpacked) }
            if (counted.total != download.packedBytes) throw IOException("got ${counted.total} bytes, expected ${download.packedBytes}")
            if (digest.hex() != download.sha256) throw IOException("checksum mismatch")
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Adds a language from a packed model file the user picked (a `.tzf.gz` from the TinyASR repository), for the
     * build without internet access. The file is accepted only if it is, byte for byte, one the catalog lists.
     * Returns the model file it installed, or null if the file is not one of them.
     */
    fun importFile(context: Context, packedFile: Uri, catalog: VoiceCatalog): String? {
        val files = VoiceModelFiles(context.applicationContext)
        val partial = File(files.destination("import").path + ".part")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val source = context.contentResolver.openInputStream(packedFile) ?: return null
            DigestInputStream(source, digest).use { packed -> unpackBounded(packed, partial) }
            val download = catalog.downloadWithChecksum(digest.hex()) ?: return null
            check(partial.renameTo(files.destination(download.file))) { "could not store ${download.file}" }
            return download.file
        } catch (e: IOException) {
            Log.e(TAG, "importing a language file failed", e)
            return null   // not a gzip file, or it could not be read
        } finally {
            partial.delete()
        }
    }

    /** Unpacks gzip data from [packed] into [unpacked], reading [packed] to its end so that all of it is hashed. */
    private fun unpackBounded(packed: java.io.InputStream, unpacked: File) {
        unpacked.outputStream().use { out ->
            val gunzip = GZIPInputStream(packed)
            val buffer = ByteArray(64 * 1024)
            var written = 0L
            while (true) {
                val count = gunzip.read(buffer)
                if (count < 0) break
                written += count
                if (written > MAX_UNPACKED_BYTES) throw IOException("the file unpacks to more than any model does")
                out.write(buffer, 0, count)
            }
        }
        while (packed.read() != -1) { /* anything after the gzip data still counts towards the checksum */ }
    }

    private fun MessageDigest.hex(): String = digest().joinToString("") { "%02x".format(it) }

    private fun setState(file: String, state: State?) {
        running.update { if (state == null) it - file else it + (file to state) }
    }

    /** Counts what is read and reports about every 256 KB. */
    private class CountingStream(source: java.io.InputStream, private val onProgress: (Long) -> Unit) : java.io.FilterInputStream(source) {
        var total = 0L
            private set
        private var reportedAt = 0L

        override fun read(): Int = super.read().also { if (it >= 0) count(1) }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            super.read(buffer, offset, length).also { if (it > 0) count(it) }

        private fun count(bytes: Int) {
            total += bytes
            if (total - reportedAt >= 256 * 1024) {
                reportedAt = total
                onProgress(total)
            }
        }
    }
}
