package com.dadplayer.backup

import android.content.Context
import android.net.Uri
import com.dadplayer.podcasts.ImportSummary
import com.dadplayer.podcasts.Opml
import com.dadplayer.podcasts.PodcastLibrary
import com.dadplayer.podcasts.Podcasts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** What an import has brought. A podcast list has no settings. */
data class Imported(val podcasts: ImportSummary, val hasSettings: Boolean)

/**
 * Saves the podcasts and the settings in a file, and brings them back. It also imports OPML, the format podcast apps share.
 *
 * The result of an import is kept until the UI consumes it, because the screen that starts it may be replaced as soon as the
 * first podcast arrives.
 */
class Backups(
    private val context: Context,
    private val podcasts: Podcasts,
    private val settings: AppSettings,
    private val scope: CoroutineScope,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()
    private val _result = MutableStateFlow<Result<Imported>?>(null)
    val result: StateFlow<Result<Imported>?> = _result.asStateFlow()

    fun consumeResult() {
        _result.value = null
    }

    /** Whether the file could be written. */
    suspend fun export(file: Uri): Boolean {
        val chosen = settings.read()
        return withContext(Dispatchers.IO) {
            runCatching {
                val backup = json.encodeToString(Backup(podcasts.transfer.export(), chosen))
                context.contentResolver.openOutputStream(file, "wt")!!.use { it.write(backup.toByteArray()) }
            }.isSuccess
        }
    }

    /** Adds what [file] has to what is already here: a backup or an OPML list. */
    fun import(file: Uri) {
        if (_importing.value) return
        _importing.value = true
        scope.launch {
            _result.value = runCatching { importFile(file) }
            _importing.value = false
            podcasts.refresh()
        }
    }

    private suspend fun importFile(file: Uri): Imported {
        val content = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(file)!!.use { it.readBytes() } }
        val backup =
            withContext(Dispatchers.Default) {
                content.decodeToString().takeIf { it.startsWith("{") }?.let { json.decodeFromString<Backup>(it) }
            }
        backup?.let { settings.restore(it.settings) }
        val library = backup?.library ?: PodcastLibrary(Opml.read(content.inputStream()))
        return Imported(withContext(Dispatchers.IO) { podcasts.transfer.import(library) }, hasSettings = backup != null)
    }
}
