package com.dadplayer.podcasts

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.dadplayer.library.DocPaths
import com.dadplayer.library.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * A subscription.
 *
 * @property etag with [modified], lets the server answer only when the feed has changed.
 * @property opened when its page was last opened. Episodes published later count as new.
 * @property problem why the last refresh failed, or empty.
 * @property named whether the user chose the title, so refreshing keeps it.
 */
@Serializable
@Entity(tableName = "podcasts")
data class Podcast(
    @PrimaryKey val id: Long,
    val url: String,
    val title: String,
    val author: String = "",
    val about: String = "",
    val image: String = "",
    val link: String = "",
    val etag: String = "",
    val modified: String = "",
    val refreshed: Long = 0,
    val opened: Long = 0,
    val problem: String = "",
    val named: Boolean = false,
) {
    /** Whether it's made of the user's own files. See [OwnAudio]. */
    val own get() = url.startsWith(LOCAL_SCHEME)
}

const val LOCAL_SCHEME = "local:"

/** The podcast that holds the files chosen one by one. */
const val INDIVIDUAL_FILES = LOCAL_SCHEME + "audios"
val INDIVIDUAL_FILES_ID = DocPaths.stableId("podcast $INDIVIDUAL_FILES")

@Serializable
@Entity(tableName = "episodes", indices = [Index("podcast"), Index("published")])
data class Episode(
    @PrimaryKey val id: Long,
    val podcast: Long,
    val title: String,
    val url: String,
    val image: String,
    val published: Long,
    val durationMs: Long,
    val size: Long,
)

/** The notes of an episode. In their own table because they are long and only one is read at a time. */
@Entity(tableName = "notes")
data class Notes(@PrimaryKey val id: Long, val html: String)

/** How far an episode was played. In its own table so that refreshing a podcast can't overwrite it. */
@Serializable
@Entity(tableName = "marks")
data class Mark(@PrimaryKey val id: Long, val positionMs: Long, val durationMs: Long, val played: Boolean, val at: Long)

/** A downloaded episode. [job] is its id in Android's download service, and [path] is empty until it finishes. */
@Entity(tableName = "downloads")
data class Download(@PrimaryKey val id: Long, val url: String, val job: Long, val path: String)

/** A podcast in a list. [fresh] counts its new episodes, and [latest] is the date of the last one. */
data class PodcastRow(@Embedded val podcast: Podcast, val fresh: Int, val latest: Long) {
    val youtube get() = YouTube.link(podcast.url) != null
}

/** An episode in a list, with its progress and its download. */
data class EpisodeRow(
    @Embedded val episode: Episode,
    val podcastTitle: String,
    val podcastImage: String,
    val positionMs: Long,
    val heardMs: Long,
    val played: Boolean,
    val job: Long?,
    val path: String?,
) {
    val id get() = episode.id
    val durationMs get() = heardMs.takeIf { it > 0 } ?: episode.durationMs
    val downloaded get() = !path.isNullOrEmpty()
    val downloading get() = job != null && !downloaded
    val started get() = !played && positionMs > 0

    /** Whether it's a video, which opens in another app. */
    val video get() = YouTube.isVideo(episode.url)

    /** Whether it's one of the user's own files, which are already on the phone. */
    val own get() = episode.url.startsWith("content:")

    fun track() = Track(
        id = episode.id,
        title = episode.title,
        artist = podcastTitle,
        albumArtist = podcastTitle,
        album = podcastTitle,
        genre = "Podcast",
        durationMs = durationMs,
        uri = episode.url,
        cover = episode.image.ifEmpty { podcastImage },
    )
}

/** Episodes with everything a list shows about them. */
private const val EPISODE_ROWS = """
    SELECT e.*, p.title AS podcastTitle, p.image AS podcastImage, IFNULL(m.positionMs, 0) AS positionMs, IFNULL(m.durationMs, 0) AS heardMs,
        IFNULL(m.played, 0) AS played, d.job AS job, d.path AS path
    FROM episodes e JOIN podcasts p ON p.id = e.podcast LEFT JOIN marks m ON m.id = e.id LEFT JOIN downloads d ON d.id = e.id """

@Dao
interface PodcastDao {
    @Query(
        """SELECT p.*, (SELECT COUNT(*) FROM episodes e LEFT JOIN marks m ON m.id = e.id
                WHERE e.podcast = p.id AND e.published > p.opened AND IFNULL(m.played, 0) = 0) AS fresh,
            IFNULL((SELECT MAX(published) FROM episodes e WHERE e.podcast = p.id), 0) AS latest
        FROM podcasts p ORDER BY fresh > 0 DESC, latest DESC, title""",
    )
    fun podcasts(): Flow<List<PodcastRow>>

    @Query("SELECT * FROM podcasts")
    suspend fun all(): List<Podcast>

    @Query("SELECT * FROM podcasts WHERE id = :id")
    suspend fun podcast(id: Long): Podcast?

    @Upsert suspend fun put(podcasts: List<Podcast>)

    @Query("UPDATE podcasts SET opened = :now WHERE id = :id")
    suspend fun markOpened(id: Long, now: Long)

    @Query("DELETE FROM podcasts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM notes WHERE id IN (SELECT id FROM episodes WHERE podcast = :podcast)")
    suspend fun deleteNotes(podcast: Long)

    @Query("DELETE FROM episodes WHERE podcast = :podcast")
    suspend fun deleteEpisodes(podcast: Long)

    @Query("$EPISODE_ROWS WHERE e.podcast = :podcast ORDER BY e.published DESC, e.title")
    fun episodes(podcast: Long): Flow<List<EpisodeRow>>

    @Query("$EPISODE_ROWS WHERE e.published > 0 ORDER BY e.published DESC LIMIT 200")
    fun latest(): Flow<List<EpisodeRow>>

    @Query("$EPISODE_ROWS WHERE m.played = 0 AND m.positionMs > 0 ORDER BY m.at DESC LIMIT 200")
    fun started(): Flow<List<EpisodeRow>>

    @Query("$EPISODE_ROWS WHERE d.id IS NOT NULL ORDER BY e.published DESC")
    fun downloaded(): Flow<List<EpisodeRow>>

    @Query("$EPISODE_ROWS WHERE e.id IN (:ids)")
    suspend fun rows(ids: List<Long>): List<EpisodeRow>

    @Query("SELECT * FROM episodes WHERE podcast = :podcast")
    suspend fun episodesOf(podcast: Long): List<Episode>

    @Query("DELETE FROM episodes WHERE id IN (:ids)")
    suspend fun deleteEpisodes(ids: List<Long>)

    @Query("DELETE FROM notes WHERE id IN (:ids)")
    suspend fun deleteNotes(ids: List<Long>)

    @Query("SELECT * FROM episodes")
    suspend fun allEpisodes(): List<Episode>

    @Upsert suspend fun putEpisodes(episodes: List<Episode>)

    /** Leaves alone the episodes that are already there. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addEpisodes(episodes: List<Episode>)

    @Upsert suspend fun putNotes(notes: List<Notes>)

    @Query("SELECT html FROM notes WHERE id = :id")
    suspend fun notes(id: Long): String?

    @Query("SELECT * FROM marks")
    suspend fun marks(): List<Mark>

    @Upsert suspend fun putMarks(marks: List<Mark>)

    @Query("SELECT * FROM downloads")
    suspend fun downloads(): List<Download>

    @Upsert suspend fun putDownload(download: Download)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteDownload(id: Long)
}

/** Subscriptions, episodes and listening progress. Any schema change needs a migration. */
@Database(entities = [Podcast::class, Episode::class, Notes::class, Mark::class, Download::class], version = 1, exportSchema = true)
abstract class PodcastDb : RoomDatabase() {
    abstract fun dao(): PodcastDao
}
