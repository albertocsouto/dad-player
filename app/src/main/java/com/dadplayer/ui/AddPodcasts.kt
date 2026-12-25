@file:OptIn(ExperimentalMaterial3Api::class)

package com.dadplayer.ui

import android.content.Context
import android.content.Intent
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.AppDialog
import com.dadplayer.ui.design.AppSheet
import com.dadplayer.ui.design.BusyLine
import com.dadplayer.ui.design.Entry
import com.dadplayer.ui.design.EntryGroup
import kotlinx.coroutines.launch

/**
 * The ways to add podcasts. Call it above the empty state, which is replaced as soon as the first podcast arrives: the dialogs
 * and pickers created here must outlive it.
 */
@Composable
fun rememberAddOptions(onAddAddress: () -> Unit): List<Entry> {
    val nav = LocalNav.current
    val import = rememberBackupImport()
    val pickFiles = rememberAudioFilesPicker()
    val pickFolder = rememberAudioFolderPicker()
    return listOf(
        Entry(Icons.Rounded.Search, stringResource(R.string.add_search), stringResource(R.string.add_search_text)) {
            nav.go(Screen.FindPodcasts)
        },
        Entry(Icons.Rounded.FileOpen, stringResource(R.string.import_file), stringResource(R.string.import_file_text), import),
        Entry(Icons.Rounded.Link, stringResource(R.string.add_address), stringResource(R.string.add_address_text), onAddAddress),
        Entry(Icons.Rounded.AudioFile, stringResource(R.string.add_files), stringResource(R.string.add_files_text), pickFiles),
        Entry(
            Icons.Rounded.CreateNewFolder,
            stringResource(R.string.add_audio_folder),
            stringResource(R.string.add_audio_folder_text),
            pickFolder,
        ),
    )
}

@Composable
fun AddPodcastSheet(ways: List<Entry>, onDismiss: () -> Unit) {
    AppSheet(stringResource(R.string.add_podcasts), onDismiss, skipPartiallyExpanded = true) {
        EntryGroup(ways.map { way -> Entry(way.icon, way.title, way.about) { close(way.onClick) } })
    }
}

private val DOWNLOADS_FOLDER = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")

private class OpenAudioFromDownloads : ActivityResultContracts.OpenMultipleDocuments() {
    override fun createIntent(context: Context, input: Array<String>) = super.createIntent(context, input).startingInDownloads()
}

fun Intent.startingInDownloads(): Intent = putExtra(DocumentsContract.EXTRA_INITIAL_URI, DOWNLOADS_FOLDER)

@Composable
fun rememberAudioFilesPicker(): () -> Unit {
    val app = LocalContext.current.app
    val playing = LocalPlaying.current
    val pick = rememberLauncherForActivityResult(OpenAudioFromDownloads()) { files ->
        if (files.isNotEmpty()) app.scope.launch { playing.say(app.podcasts.own.addFiles(files)) }
    }
    return { pick.launch(arrayOf("audio/*", "application/ogg")) }
}

@Composable
private fun rememberAudioFolderPicker(): () -> Unit {
    val app = LocalContext.current.app
    val playing = LocalPlaying.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        if (folder != null) app.scope.launch { playing.say(app.podcasts.own.addFolder(folder)) }
    }
    return { pick.launch(DOWNLOADS_FOLDER) }
}

@Composable
fun AddressDialog(form: AddressForm) {
    val playing = LocalPlaying.current
    LaunchedEffect(form.hasSucceeded) {
        if (form.hasSucceeded) playing.say(R.string.podcast_added)
        form.consumeSuccess()
    }
    if (!form.isOpen) return
    AppDialog(
        title = stringResource(R.string.add_address_title),
        onDismiss = form::close,
        confirm = Action(stringResource(R.string.add), form::submit),
        canConfirm = form.canSubmit,
        hasTextField = true,
    ) {
        OutlinedTextField(
            value = form.address,
            onValueChange = form::type,
            singleLine = true,
            enabled = !form.isAdding,
            isError = form.problem != null,
            label = { Text(stringResource(R.string.address)) },
            placeholder = { Text(stringResource(R.string.address_example)) },
            supportingText = { Text(form.problem ?: stringResource(R.string.address_hint)) },
        )
        BusyLine(form.isAdding)
    }
}
