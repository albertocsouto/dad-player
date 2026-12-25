@file:OptIn(ExperimentalMaterial3Api::class)

package com.dadplayer.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.backup.Imported
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.AppDialog
import com.dadplayer.ui.design.BusyLine
import com.dadplayer.ui.design.Paragraph
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Both open in the same folder, so the backup is easy to find when importing it. */
private class CreateBackup : ActivityResultContracts.CreateDocument("application/json") {
    override fun createIntent(context: Context, input: String) = super.createIntent(context, input).startingInDownloads()
}

private class OpenBackup : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>) = super.createIntent(context, input).startingInDownloads()
}

/** Asks where to save a backup, and saves it. */
@Composable
fun rememberBackupExport(): () -> Unit {
    val app = LocalContext.current.app
    val playing = LocalPlaying.current
    val name = stringResource(R.string.app_name)
    val create = rememberLauncherForActivityResult(CreateBackup()) { file ->
        if (file == null) return@rememberLauncherForActivityResult
        app.scope.launch { playing.say(if (app.backups.export(file)) R.string.backup_saved else R.string.file_not_saved) }
    }
    return { create.launch("$name ${LocalDate.now()}.json") }
}

/** Asks for a backup or a podcast list, and says what it has brought. */
@Composable
fun rememberBackupImport(): () -> Unit {
    val backups = LocalContext.current.app.backups
    val playing = LocalPlaying.current
    val isImporting by backups.importing.collectAsStateWithLifecycle()
    val result by backups.result.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(OpenBackup()) { file -> file?.let(backups::import) }
    LaunchedEffect(result) {
        if (result?.isFailure == true) {
            playing.say(R.string.import_not_valid)
            backups.consumeResult()
        }
    }
    if (isImporting) AppDialog(stringResource(R.string.importing), onDismiss = {}, dismiss = null) { BusyLine() }
    result?.getOrNull()?.let { ImportedDialog(it, onDismiss = backups::consumeResult) }
    return { pick.launch(arrayOf("*/*")) }
}

@Composable
private fun ImportedDialog(imported: Imported, onDismiss: () -> Unit) =
    AppDialog(imported.title(), onDismiss, confirm = Action(stringResource(R.string.ok), onDismiss), dismiss = null) {
        Paragraph(imported.summary())
    }

@Composable
private fun Imported.title() = when (podcasts.podcasts) {
    0 -> stringResource(if (podcasts.known == 0) R.string.import_done else R.string.import_nothing_new)
    else -> pluralStringResource(R.plurals.podcasts_added, podcasts.podcasts, podcasts.podcasts)
}

@Composable
private fun Imported.summary(): String = podcasts.run {
    listOfNotNull(
        if (podcasts > 0 && !hasSettings) stringResource(R.string.import_looking) else null,
        if (podcasts > 0 && known > 0) pluralStringResource(R.plurals.import_known, known, known) else null,
        if (heard > 0) pluralStringResource(R.plurals.import_heard, heard, heard) else null,
        if (hasSettings) stringResource(R.string.import_settings) else null,
    ).joinToString("\n\n")
}
