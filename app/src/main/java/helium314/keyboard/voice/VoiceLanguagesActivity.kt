// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.Theme

/**
 * The voice typing languages: which are on the phone, and downloading or removing the others. Opened from the app's
 * settings, and by the keyboard when the mic is pressed for a language that is not downloaded yet.
 */
class VoiceLanguagesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val wanted = intent.getStringExtra(EXTRA_LANGUAGE_CODE)
        setContent {
            Theme {
                Surface(Modifier.fillMaxSize()) { VoiceLanguagesScreen(wanted) }
            }
        }
    }

    companion object {
        private const val EXTRA_LANGUAGE_CODE = "language"

        /** [wanted] is the code of a language to list first, because the user has just asked to dictate in it. */
        fun intent(context: Context, wanted: VoiceLanguage? = null): Intent =
            Intent(context, VoiceLanguagesActivity::class.java).putExtra(EXTRA_LANGUAGE_CODE, wanted?.code)
    }
}

@Composable
private fun VoiceLanguagesScreen(wantedCode: String?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val catalog = remember { VoiceCatalog.get(context) }
    val files = remember { VoiceModelFiles(context.applicationContext) }
    val downloads by VoiceModelDownloads.states.collectAsState()
    var deletions by remember { mutableIntStateOf(0) }   // makes the list look at the files again after a delete
    var search by rememberSaveable { mutableStateOf("") }

    // Read in composition so that a finished download (which leaves `downloads`) or a delete refreshes the list.
    val installed = remember(downloads, deletions) { catalog.languages.filter(files::isInstalled).toSet() }
    val shown = catalog.languages
        .filter { search.isBlank() || it.label.contains(search.trim(), ignoreCase = true) || it.displayName.contains(search.trim(), ignoreCase = true) }
        .sortedWith(compareBy({ it.code != wantedCode }, { it !in installed }, { it.label }))

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.voice_languages_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.voice_languages_explanation),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = search, onValueChange = { search = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.voice_languages_search)) },
            )
        }
        HorizontalDivider()
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.code }) { language ->
                LanguageRow(
                    language = language,
                    packedBytes = catalog.download(language).packedBytes,
                    isInstalled = language in installed,
                    isBundled = files.isBundled(language),
                    download = downloads[language.modelFile],
                    onDownload = { VoiceModelDownloads.start(context, catalog.download(language)) },
                    onCancel = { VoiceModelDownloads.cancel(language.modelFile) },
                    onDelete = {
                        files.delete(language)
                        deletions++
                    },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun LanguageRow(
    language: VoiceLanguage, packedBytes: Long, isInstalled: Boolean, isBundled: Boolean,
    download: VoiceModelDownloads.State?, onDownload: () -> Unit, onCancel: () -> Unit, onDelete: () -> Unit,
) {
    val megabytes = (packedBytes + 500_000) / 1_000_000
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(language.label, style = MaterialTheme.typography.titleMedium)
            val status = when {
                download is VoiceModelDownloads.State.Running -> stringResource(R.string.voice_language_downloading, (download.progress * 100).toInt())
                download is VoiceModelDownloads.State.Failed -> stringResource(R.string.voice_language_failed)
                isBundled -> stringResource(R.string.voice_language_included)
                isInstalled -> stringResource(R.string.voice_language_installed)
                else -> stringResource(R.string.voice_language_size, megabytes)
            }
            Text(
                status, style = MaterialTheme.typography.bodyMedium,
                color = if (download is VoiceModelDownloads.State.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (download is VoiceModelDownloads.State.Running) {
                LinearProgressIndicator(progress = { download.progress }, modifier = Modifier.fillMaxWidth())
            }
        }
        when {
            download is VoiceModelDownloads.State.Running -> TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) }
            isBundled -> Unit
            isInstalled -> TextButton(onClick = onDelete) { Text(stringResource(R.string.voice_language_delete)) }
            else -> OutlinedButton(onClick = onDownload) {
                Text(stringResource(if (download is VoiceModelDownloads.State.Failed) R.string.voice_language_retry else R.string.voice_language_download))
            }
        }
    }
}
