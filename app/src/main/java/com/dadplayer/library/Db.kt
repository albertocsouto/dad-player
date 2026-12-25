package com.dadplayer.library

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** SQLite limits the number of variables in a query, so long lists are split. */
const val ROWS_PER_QUERY = 500

@Entity(tableName = "queue", primaryKeys = ["deck", "position"])
data class QueueEntry(val deck: String, val position: Int, val trackId: Long)

@Entity(tableName = "decks")
data class DeckState(
    @PrimaryKey val deck: String,
    val index: Int,
    val positionMs: Long,
    val volume: Float,
    val shuffle: Boolean,
    val repeat: Int,
)

/** The facts that tell whether a file has changed since its tags were read. */
data class Stamp(val id: Long, val size: Long, val modified: Long, val uri: String, val cover: String)

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks")
    fun all(): Flow<List<Track>>

    @Query("SELECT id, size, modified, uri, cover FROM tracks")
    suspend fun stamps(): List<Stamp>

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<Track>

    @Upsert suspend fun upsert(tracks: List<Track>)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)
}

@Dao
abstract class DeckDao {
    @Query("SELECT * FROM decks WHERE deck = :deck")
    abstract suspend fun state(deck: String): DeckState?

    @Query("SELECT trackId FROM queue WHERE deck = :deck ORDER BY position")
    abstract suspend fun queue(deck: String): List<Long>

    @Upsert abstract suspend fun putState(state: DeckState)

    @Query("DELETE FROM queue WHERE deck = :deck")
    protected abstract suspend fun clearQueue(deck: String)

    @Insert protected abstract suspend fun putQueue(items: List<QueueEntry>)

    @Transaction
    open suspend fun replaceQueue(deck: String, queue: List<Long>) {
        clearQueue(deck)
        queue.mapIndexed { position, trackId -> QueueEntry(deck, position, trackId) }.chunked(ROWS_PER_QUERY).forEach { putQueue(it) }
    }
}

/** The music library, the playlists and the state of both players. Any schema change needs a migration. */
@Database(
    entities = [Track::class, QueueEntry::class, DeckState::class, PlaylistRow::class, PlaylistItem::class],
    version = 2,
    exportSchema = true,
)
abstract class Db : RoomDatabase() {
    abstract fun tracks(): TrackDao
    abstract fun decks(): DeckDao
    abstract fun playlists(): PlaylistDao
}
