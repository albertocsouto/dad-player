package com.dadplayer.podcasts

import android.content.Context
import com.dadplayer.R
import com.dadplayer.library.Library
import com.dadplayer.library.ROWS_PER_QUERY
import com.dadplayer.library.Track
import java.io.IOException
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private const val STALE_AFTER_MS = 60 * 60_000L
private const val PARALLEL_REFRESHES = 6
private const val KEEP_LOADED_MS = 5_000L

/** What the players need to know about episodes, and what they report back. */
interface EpisodeSource {
    fun startPosition(id: Long): Long

    fun reportProgress(id: Long, positionMs: Long, durationMs: Long, finished: Boolean)

    /** The path of a downloaded episode, or null. */
    fun localFile(id: Long): String?
}

/** How many podcasts have been refreshed so far. */
data class Refreshing(val done: Int = 0, val total: Int = 0)

/** The app's entry point to podcasts: subscriptions, episodes, downloads and progress. */
class Podcasts(private val context: Context, db: PodcastDb, library: Library, private val scope: CoroutineScope) : EpisodeSource {
    private val dao = db.dao()
    private val reader = PodcastReader(context, dao)
    val progress = Progress(dao, scope)
    val downloads = Downloads(context, dao, scope)
    val own = OwnAudio(context, library, dao)
    val transfer = PodcastTransfer(dao, progress)

    override fun startPosition(id: Long) = progress.startPosition(id)
    override fun reportProgress(id: Long, positionMs: Long, durationMs: Long, finished: Boolean) =
        progress.report(id, positionMs, durationMs, finished)
    override fun localFile(id: Long) = downloads.file(id)

    val podcasts = dao.podcasts().stateInScope()
    val latest = dao.latest().stateInScope()
    val started = dao.started().stateInScope()
    val downloaded = dao.downloaded().stateInScope()

    /** Null until it loads. Stays loaded for a while without collectors, so moving between pages doesn't reload it. */
    private fun <T> Flow<T>.stateInScope(): StateFlow<T?> = stateIn(scope, SharingStarted.WhileSubscribed(KEEP_LOADED_MS), null)

    fun episodes(podcast: Long) = dao.episodes(podcast)
    suspend fun notes(id: Long) = dao.notes(id).orEmpty()

    /** The episodes in the order of [ids], skipping the unknown ones. */
    suspend fun tracks(ids: List<Long>): List<Track> {
        val rows = ids.chunked(ROWS_PER_QUERY).flatMap { dao.rows(it) }.associateBy { it.id }
        return ids.mapNotNull { rows[it]?.track() }
    }

    private val _refreshing = MutableStateFlow<Refreshing?>(null)
    val refreshing: StateFlow<Refreshing?> = _refreshing.asStateFlow()
    private var lastRefreshAt = 0L

    fun refreshIfStale() {
        if (System.currentTimeMillis() - lastRefreshAt > STALE_AFTER_MS) refresh()
    }

    /** Looks for new episodes in every podcast, or in [only] one. */
    fun refresh(only: Long? = null) {
        if (_refreshing.value != null) return
        _refreshing.value = Refreshing()
        if (only == null) lastRefreshAt = System.currentTimeMillis()
        scope.launch {
            try {
                val podcasts = withContext(Dispatchers.IO) { dao.all() }.filter { only == null || it.id == only }
                _refreshing.value = Refreshing(total = podcasts.size)
                refreshAll(podcasts)
            } finally {
                _refreshing.value = null
            }
        }
    }

    private suspend fun refreshAll(podcasts: List<Podcast>) = coroutineScope {
        val permits = Semaphore(PARALLEL_REFRESHES)
        podcasts.map { podcast ->
            async {
                permits.withPermit { withContext(Dispatchers.IO) { refreshAndSave(podcast) } }
                _refreshing.update { it?.copy(done = it.done + 1) }
            }
        }.awaitAll()
    }

    /** Android doesn't notify changes in the user's files, so they are checked when the app comes back to the foreground. */
    fun refreshOwnAudio() {
        scope.launch(Dispatchers.IO) { dao.all().filter { it.own }.forEach { refreshAndSave(it) } }
    }

    private suspend fun refreshAndSave(podcast: Podcast) {
        val seen = if (podcast.own) own.refresh(podcast) else reader.refresh(podcast)
        val current = dao.podcast(podcast.id) ?: return
        dao.put(listOf(seen.copy(opened = current.opened)))
    }

    /**
     * Follows the podcast at [url]: a feed, a web page that links to one, or any YouTube link. Returns null, or why it
     * failed.
     */
    suspend fun add(url: String): String? = withContext(Dispatchers.IO) {
        val address = try {
            YouTube.link(url)?.let(reader::channelFeed) ?: Feeds.address(url)
        } catch (e: Exception) {
            return@withContext context.getString(if (e is IOException) Http.explain(e) else R.string.youtube_channel_not_found)
        }
        val problem = follow(address) ?: return@withContext null
        val feedNamedByThePage = runCatching { reader.pageAt(address).feed }.getOrNull()?.let { URL(URL(address), it).toString() }
        if (feedNamedByThePage == null || feedNamedByThePage == address) problem else follow(feedNamedByThePage)
    }

    private suspend fun follow(address: String): String? {
        val id = Feeds.podcastId(address)
        if (dao.podcast(id) != null) return context.getString(R.string.already_followed)
        val podcast = reader.refresh(Podcast(id, address, title = address.substringAfter("://"), opened = System.currentTimeMillis()))
        if (podcast.problem.isEmpty()) dao.put(listOf(podcast))
        return podcast.problem.ifEmpty { null }
    }

    /** Reads a podcast without following it. */
    suspend fun preview(address: String): Result<Feed> = withContext(Dispatchers.IO) { runCatching { reader.preview(address) } }

    /** Deletes a podcast and its downloads, but keeps the progress in case the user follows it again. */
    fun unfollow(id: Long) {
        scope.launch(Dispatchers.IO) {
            val episodes = dao.episodesOf(id).mapTo(HashSet()) { it.id }
            dao.downloads().filter { it.id in episodes }.forEach { downloads.discard(it.id) }
            dao.podcast(id)?.takeIf { it.own }?.let { own.releaseFiles(it) }
            dao.deleteNotes(id)
            dao.deleteEpisodes(id)
            dao.delete(id)
        }
    }

    fun removeFile(row: EpisodeRow) {
        scope.launch(Dispatchers.IO) { own.removeFile(row) }
    }

    /** Resets the count of new episodes. */
    fun markOpened(podcast: Long) {
        scope.launch(Dispatchers.IO) { dao.markOpened(podcast, System.currentTimeMillis()) }
    }
}
