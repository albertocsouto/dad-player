package com.dadplayer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.Entry
import com.dadplayer.ui.design.EntryGroup
import com.dadplayer.ui.design.LocalDark
import com.dadplayer.ui.design.SectionTitle
import com.dadplayer.ui.design.Space

@Composable
fun SettingsPage() {
    val context = LocalContext.current
    val app = context.app
    val nav = LocalNav.current
    val playing = LocalPlaying.current
    val index = LocalIndex.current
    val folders by app.library.folders.collectAsStateWithLifecycle()
    val kids by app.library.kidsFolders.collectAsStateWithLifecycle()
    val volumes = app.decks.volumes
    var theme by remember { mutableStateOf(false) }
    var limit by remember { mutableStateOf(false) }
    val export = rememberBackupExport()
    val import = rememberBackupImport()
    if (theme) ThemeSheet(app.themes) { theme = false }
    if (limit) VolumeLimitDialog(volumes.limit, volumes::changeLimit) { limit = false }

    val themes = app.themes
    val themeNow = if (LocalDark.current) themes.dark else themes.light
    val themeText = "${stringResource(themes.appearance.title)} · ${themeNow.name}"
    val hasLimit = volumes.limit < 1f
    val limitNow = if (hasLimit) stringResource(R.string.limit_now, percent(volumes.limit)) else stringResource(R.string.limit_none)
    val musicNow = listOfNotNull(
        pluralStringResource(R.plurals.folder_count, folders.size, folders.size),
        if (kids.isEmpty()) null else pluralStringResource(R.plurals.kids_folder_count, kids.size, kids.size),
        songCount(index.folderCounts.values.sum()),
    ).joinToString(" · ")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = Space.small)) {
        EntryGroup(
            listOf(
                Entry(
                    Icons.Rounded.Palette,
                    stringResource(R.string.theme),
                    themeText,
                ) { theme = true },
                Entry(Icons.Rounded.Lock, stringResource(R.string.limit_title), limitNow) { limit = true },
            ),
        )
        SectionTitle(stringResource(R.string.tab_music))
        EntryGroup(
            listOf(
                Entry(Icons.Rounded.Folder, stringResource(R.string.folders), musicNow) { nav.go(Screen.MusicFolders) },
                Entry(Icons.Rounded.Refresh, stringResource(R.string.rescan), stringResource(R.string.rescan_text)) {
                    app.library.rescan()
                    playing.say(R.string.looking_for_music)
                },
            ),
        )
        SectionTitle(stringResource(R.string.tab_podcasts))
        EntryGroup(
            listOf(
                Entry(Icons.Rounded.Public, stringResource(R.string.country), app.podcastCountry.description()) {
                    nav.go(Screen.Countries)
                },
            ),
        )
        SectionTitle(stringResource(R.string.backup))
        EntryGroup(
            listOf(
                Entry(Icons.Rounded.FileUpload, stringResource(R.string.export), stringResource(R.string.export_text), export),
                Entry(Icons.Rounded.FileDownload, stringResource(R.string.import_file), stringResource(R.string.import_file_text), import),
            ),
        )
        SectionTitle(stringResource(R.string.help))
        EntryGroup(
            listOf(
                Entry(Icons.Rounded.History, stringResource(R.string.log), stringResource(R.string.log_reason)) {
                    nav.go(Screen.PlaybackLog)
                },
            ),
        )
        Version()
    }
}

@Composable
private fun Version() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Details(
        "${stringResource(R.string.app_name)} $version",
        Modifier.fillMaxWidth().padding(vertical = Space.wide),
        align = TextAlign.Center,
    )
}
