// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.Theme
import kotlin.concurrent.thread

/**
 * The voice typing languages: which are on the phone, and downloading or removing the others. Opened from the app's
 * settings, and by the keyboard when the mic is pressed for a language that is not downloaded yet.
 */
class VoiceLanguagesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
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
    var deletions by remember { mutableIntStateOf(0) }   // makes the list look at the files again after a change
    val hasInternetPermission = remember { VoiceModelDownloads.hasInternetPermission(context) }
    var internetAllowed by remember { mutableStateOf(VoiceModelDownloads.isInternetAllowed(context)) }
    var importMessage by remember { mutableStateOf<String?>(null) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importMessage = context.getString(R.string.voice_import_working)
        thread(name = "VoiceModelImport") {
            val installedFile = VoiceModelDownloads.importFile(context.applicationContext, uri, catalog)
            val names = catalog.languages.filter { it.modelFile == installedFile }.joinToString(", ") { it.localizedLabel }
            importMessage = if (installedFile == null) context.getString(R.string.voice_import_rejected)
                else context.getString(R.string.voice_import_done, names)
            deletions++
        }
    }
    var search by rememberSaveable { mutableStateOf("") }

    // Read in composition so that a finished download (which leaves `downloads`) or a delete refreshes the list.
    val installed = remember(downloads, deletions) { catalog.languages.filter(files::isInstalled).toSet() }
    val shown = catalog.languages
        .filter { language -> search.isBlank() || listOf(language.localizedLabel, language.label, language.displayName).any { it.contains(search.trim(), ignoreCase = true) } }
        .sortedWith(compareBy({ it.code != wantedCode }, { it !in installed }, { it.localizedLabel }))

    // A language moves up to the ones on the phone when its download finishes, which can take its row out of view.
    val list = rememberLazyListState()
    var followedCode by remember { mutableStateOf<String?>(null) }   // the language whose Download was pressed last
    LaunchedEffect(installed) {
        val row = shown.indexOfFirst { it.code == followedCode && it in installed }
        if (row < 0) return@LaunchedEffect
        followedCode = null
        withFrameNanos { }   // the list is laid out in its new order only after this frame
        val view = list.layoutInfo
        val isInView = view.visibleItemsInfo.any {
            it.index == row && it.offset >= view.viewportStartOffset && it.offset + it.size <= view.viewportEndOffset
        }
        if (!isInView) list.animateScrollToItem(row)
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.voice_languages_title), style = MaterialTheme.typography.headlineMedium)
            Text(
                stringResource(if (hasInternetPermission) R.string.voice_languages_explanation else R.string.voice_languages_explanation_offline),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasInternetPermission) {
                // The kill switch: off, the app opens no connection at all.
                Row(
                    Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(24.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.voice_internet_switch), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(if (internetAllowed) R.string.voice_internet_on else R.string.voice_internet_off),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = internetAllowed, onCheckedChange = {
                        VoiceModelDownloads.setInternetAllowed(context, it)
                        internetAllowed = it
                    })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = { filePicker.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.voice_import_button)) }
                importMessage?.let { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium) }
            }
            TextField(
                value = search, onValueChange = { search = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.voice_languages_search)) },
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(shown, key = { it.code }) { language ->
                LanguageRow(
                    language = language,
                    packedBytes = catalog.download(language).packedBytes,
                    isInstalled = language in installed,
                    isBundled = files.isBundled(language),
                    download = downloads[language.modelFile],
                    canDownload = internetAllowed,
                    onDownload = {
                        followedCode = language.code
                        VoiceModelDownloads.start(context, catalog.download(language))
                    },
                    onCancel = { VoiceModelDownloads.cancel(language.modelFile) },
                    onDelete = {
                        files.delete(language)
                        deletions++
                    },
                )
            }
        }
    }
}

@Composable
private fun LanguageRow(
    language: VoiceLanguage, packedBytes: Long, isInstalled: Boolean, isBundled: Boolean,
    download: VoiceModelDownloads.State?, canDownload: Boolean, onDownload: () -> Unit, onCancel: () -> Unit, onDelete: () -> Unit,
) {
    val megabytes = (packedBytes + 500_000) / 1_000_000
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(5.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(language.localizedLabel, style = MaterialTheme.typography.titleMedium)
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
            else -> FilledTonalButton(onClick = onDownload, enabled = canDownload) {
                Text(stringResource(if (download is VoiceModelDownloads.State.Failed) R.string.voice_language_retry else R.string.voice_language_download))
            }
        }
    }
}
