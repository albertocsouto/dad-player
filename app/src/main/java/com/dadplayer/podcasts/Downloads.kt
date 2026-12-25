package com.dadplayer.podcasts

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.Cursor
import android.os.Environment
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.dadplayer.playback.PlaybackLog
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NOT_ENQUEUED = -1L
private const val DEFAULT_EXTENSION = "mp3"

/** Downloaded episodes. Android's download service does the work, so downloads continue with the app closed. */
class Downloads(private val context: Context, private val dao: PodcastDao, private val scope: CoroutineScope) {
    private val downloadManager = context.getSystemService(DownloadManager::class.java)
    private val files = ConcurrentHashMap<Long, String>()
    private val resolvingRedirects = ConcurrentHashMap.newKeySet<Long>()

    private val _failed = MutableStateFlow<String?>(null)

    /** Title of the last episode that failed to download, until [consumeFailure] is called. */
    val failed: StateFlow<String?> = _failed.asStateFlow()
    fun consumeFailure() {
        _failed.value = null
    }

    init {
        scope.launch(Dispatchers.IO) {
            dao.downloads().filter { it.path.isNotEmpty() }.forEach { files[it.id] = it.path }
            recordFinished()
        }
        listenForFinishedDownloads()
    }

    private fun listenForFinishedDownloads() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                scope.launch(Dispatchers.IO) { recordFinished() }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    fun file(id: Long) = files[id]?.takeIf { File(it).exists() }

    fun start(row: EpisodeRow) {
        scope.launch(Dispatchers.IO) {
            resolvingRedirects += row.id
            dao.putDownload(Download(row.id, row.episode.url, NOT_ENQUEUED, path = ""))
            val address = addressAfterRedirects(row.episode.url)
            resolvingRedirects -= row.id
            val wasCancelled = dao.downloads().none { it.id == row.id }
            if (!wasCancelled) dao.putDownload(Download(row.id, row.episode.url, downloadManager.enqueue(request(row, address)), path = ""))
        }
    }

    /**
     * Android's service gives up at the fifth redirect, and episode URLs often go through several that count listeners, so
     * they are followed first.
     */
    private fun addressAfterRedirects(url: String) = runCatching { Http.addressAfterRedirects(url) }.getOrDefault(url)

    private fun request(row: EpisodeRow, address: String): DownloadManager.Request {
        val fileName = "${-row.id}.${extensionOf(row.episode.url)}"
        File(context.getExternalFilesDir(Environment.DIRECTORY_PODCASTS), fileName).delete()
        return DownloadManager.Request(address.toUri())
            .setTitle(row.episode.title)
            .setDescription(row.podcastTitle)
            .addRequestHeader("User-Agent", Http.USER_AGENT)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_PODCASTS, fileName)
    }

    private fun extensionOf(url: String) =
        url.substringBefore('?').substringAfterLast('.', "").takeIf { it.length in 2..4 } ?: DEFAULT_EXTENSION

    fun remove(id: Long) {
        scope.launch(Dispatchers.IO) { discard(id) }
    }

    /** Deletes a download, or cancels it if it hasn't finished. */
    suspend fun discard(id: Long) {
        val download = dao.downloads().firstOrNull { it.id == id } ?: return
        dao.deleteDownload(id)
        files.remove(id)
        if (download.job != NOT_ENQUEUED) downloadManager.remove(download.job)
        if (download.path.isNotEmpty()) File(download.path).delete()
    }

    /** Progress of every job, from 0 to 1. */
    suspend fun progress(): Map<Long, Float> = withContext(Dispatchers.IO) {
        downloadManager.query(DownloadManager.Query()).use { row ->
            buildMap {
                while (row.moveToNext()) {
                    val total = row.number(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    val done = row.number(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    put(row.number(DownloadManager.COLUMN_ID), if (total > 0) done.toFloat() / total else 0f)
                }
            }
        }
    }

    /** Records the downloads that have ended, including while the app was closed. */
    private suspend fun recordFinished() {
        for (download in dao.downloads().filter { it.path.isEmpty() }) {
            if (download.job == NOT_ENQUEUED) forgetIfNeverEnqueued(download) else recordResult(download)
        }
    }

    private suspend fun forgetIfNeverEnqueued(download: Download) {
        if (download.id !in resolvingRedirects) dao.deleteDownload(download.id)
    }

    private suspend fun recordResult(download: Download) =
        downloadManager.query(DownloadManager.Query().setFilterById(download.job)).use { row ->
            when (if (row.moveToFirst()) row.status() else DownloadManager.STATUS_FAILED) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val path = row.getString(row.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)).toUri().path.orEmpty()
                    files[download.id] = path
                    dao.putDownload(download.copy(path = path))
                }

                DownloadManager.STATUS_FAILED -> {
                    PlaybackLog.add("Download failed: ${download.url.substringAfter("://").substringBefore('/')}")
                    _failed.value = dao.rows(listOf(download.id)).firstOrNull()?.episode?.title
                    discard(download.id)
                }
            }
        }

    private fun Cursor.number(column: String) = getLong(getColumnIndexOrThrow(column))
    private fun Cursor.status() = getInt(getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
}
