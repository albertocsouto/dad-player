package com.dadplayer.ui

import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.library.DocPaths
import com.dadplayer.library.FolderNode
import com.dadplayer.library.FolderSets
import com.dadplayer.library.Index
import com.dadplayer.library.folderTree
import com.dadplayer.ui.design.AppRow
import com.dadplayer.ui.design.AppSheet
import com.dadplayer.ui.design.BusyLine
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.ItemTitle
import com.dadplayer.ui.design.MainAction
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.RowIcon
import com.dadplayer.ui.design.SecondaryAction
import com.dadplayer.ui.design.SectionTitle
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.colorsOf
import com.dadplayer.ui.design.joinFacts
import com.dadplayer.ui.design.marginsToButton
import com.dadplayer.ui.design.sideMargins

private val MUSIC_FOLDER = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Music")

/** Opens Android's folder picker. The app only gets access to the folder chosen. */
@Composable
fun rememberFolderPicker(): () -> Unit {
    val library = LocalContext.current.app.library
    val playing = LocalPlaying.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            library.addFolder(tree)
            playing.say(R.string.reading_folder, library.label(tree))
        }
    }
    return { pick.launch(MUSIC_FOLDER) }
}

@Composable
fun MusicFoldersPage() {
    val library = LocalContext.current.app.library
    val folders by library.folders.collectAsStateWithLifecycle()
    val scanning by library.scanning.collectAsStateWithLifecycle()
    val index = LocalIndex.current
    val pick = rememberFolderPicker()
    val kids by library.kidsFolders.collectAsStateWithLifecycle()
    val kidsColor = colorsOf(LocalPlaying.current.decks.speaker).main
    var choosing by remember { mutableStateOf(false) }
    if (choosing) KidsFolderSheet(index, kids) { choosing = false }
    LazyColumn(Modifier.fillMaxSize()) {
        item { Details(stringResource(R.string.folders_text), Modifier.sideMargins(vertical = Space.small)) }
        item { SectionTitle(stringResource(R.string.music_folders)) }
        if (folders.isEmpty()) item { Details(stringResource(R.string.none_yet), Modifier.sideMargins(vertical = Space.small)) }
        items(folders, key = { it.toString() }) { folder ->
            val name = library.label(folder)
            val path = DocPaths.folderOf(DocumentsContract.getTreeDocumentId(folder) + "/x")
            FolderInUse(
                icon = { RowIcon(Icons.Rounded.Folder) },
                name = name,
                details = songCount(index.songsUnder(path)),
                removing = stringResource(R.string.remove_folder, name),
                modifier = Modifier.animateItem(),
            ) { library.removeFolder(folder) }
        }
        item {
            MainAction(
                stringResource(R.string.add_folder),
                Modifier.sideMargins(Space.small),
                icon = Icons.Rounded.CreateNewFolder,
                onClick = pick,
            )
        }
        item { SectionTitle(stringResource(R.string.kids_folders)) }
        item { Details(stringResource(R.string.kids_folders_text), Modifier.sideMargins(vertical = Space.tiny)) }
        items(kids.sorted(), key = { "kids:$it" }) { path ->
            val name = path.trimEnd('/').substringAfterLast('/')
            FolderInUse(
                icon = { RowIcon(Icons.Rounded.ChildCare, kidsColor) },
                name = name,
                details = joinFacts(path.trimEnd('/').replace("/", " › "), songCount(index.songsUnder(path))),
                removing = stringResource(R.string.unmark_kids_folder, name),
                modifier = Modifier.animateItem(),
            ) { library.markKids(path, false) }
        }
        item {
            SecondaryAction(stringResource(R.string.mark_kids_folder), Modifier.sideMargins(Space.small), icon = Icons.Rounded.ChildCare) {
                choosing =
                    true
            }
        }
        if (scanning) item { LookingForMusic() }
        item { Details(stringResource(R.string.folders_limits), Modifier.sideMargins(vertical = Space.large)) }
    }
}

@Composable
private fun FolderInUse(
    icon: @Composable () -> Unit,
    name: String,
    details: String,
    removing: String,
    modifier: Modifier,
    onRemove: () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().marginsToButton(vertical = Space.small),
        horizontalArrangement = Arrangement.spacedBy(Space.large),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Column(Modifier.weight(1f)) {
            ItemTitle(name)
            Details(details)
        }
        IconAction(Icons.Rounded.Close, removing, onClick = onRemove)
    }
}

@Composable
private fun LookingForMusic() {
    Column(Modifier.fillMaxWidth().sideMargins(vertical = Space.medium), verticalArrangement = Arrangement.spacedBy(Space.small)) {
        Details(stringResource(R.string.looking_for_music))
        BusyLine()
    }
}

/** Browses the folders of the library to mark those with children's music. */
@Composable
private fun KidsFolderSheet(index: Index, kids: Set<String>, onDismiss: () -> Unit) {
    val tree = remember(index) { folderTree(index.folderCounts) }
    val theOnlyTopFolder = tree.children.singleOrNull()?.path
    var at by remember { mutableStateOf(theOnlyTopFolder.orEmpty()) }
    val folder = tree.find(at) ?: tree
    AppSheet(stringResource(R.string.kids_folder_question), onDismiss, skipPartiallyExpanded = true, scrollsItself = true) {
        WhereItIs(at, onUp = { at = folderAbove(at) })
        LazyColumn(contentPadding = PaddingValues(bottom = Space.wide)) {
            if (at.isNotEmpty()) item(key = "here") { KidsFolderRow(folder, stringResource(R.string.whole_folder), kids, opens = false) {} }
            items(folder.children, key = { it.path }) { child ->
                KidsFolderRow(child, child.name, kids, opens = child.children.isNotEmpty()) { at = child.path }
            }
        }
    }
}

private fun folderAbove(path: String) = path.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }

@Composable
private fun WhereItIs(path: String, onUp: () -> Unit) {
    val names = listOf(stringResource(R.string.phone)) + path.split('/').filter { it.isNotEmpty() }
    Row(Modifier.fillMaxWidth().heightIn(min = Measure.touch).marginsToButton(), verticalAlignment = Alignment.CenterVertically) {
        ItemTitle(names.joinToString(" › "), Modifier.weight(1f))
        if (path.isNotEmpty()) IconAction(Icons.Rounded.ArrowUpward, stringResource(R.string.folder_up), onClick = onUp)
    }
}

/** Tapping the row opens the folder, if it has subfolders. The button marks or unmarks it. */
@Composable
private fun KidsFolderRow(folder: FolderNode, title: String, kids: Set<String>, opens: Boolean, onOpen: () -> Unit) {
    val library = LocalContext.current.app.library
    val isMarked = folder.path in kids
    val isInsideMarked = !isMarked && FolderSets.contains(kids, folder.path)
    val marked = MaterialTheme.colorScheme.primary
    val inside = folder.children.size.takeIf { it > 0 && opens }?.let { pluralStringResource(R.plurals.subfolder_count, it, it) }
    val whose = if (isMarked || isInsideMarked) stringResource(R.string.for_children) else null
    fun toggle() = library.markKids(folder.path, !isMarked)
    AppRow(
        title = title,
        onClick = {
            if (opens) {
                onOpen()
            } else if (!isInsideMarked) {
                toggle()
            }
        },
        details = joinFacts(songCount(folder.songs), inside, whose),
        leading = { RowIcon(Icons.Rounded.Folder) },
        trailing = {
            when {
                isMarked -> IconAction(
                    Icons.Rounded.CheckCircle,
                    stringResource(R.string.folder_is_kids_undo, folder.name),
                    tint = marked,
                    onClick = ::toggle,
                )

                isInsideMarked -> IconAction(
                    Icons.Rounded.CheckCircle,
                    stringResource(R.string.folder_is_kids, folder.name),
                    enabled = false,
                    tint = marked,
                ) {}

                else -> IconAction(Icons.Rounded.Add, stringResource(R.string.folder_mark_kids, folder.name), onClick = ::toggle)
            }
        },
    )
}
