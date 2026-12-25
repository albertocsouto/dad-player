package com.dadplayer.library

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Entity(tableName = "playlists")
data class PlaylistRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val created: Long)

@Entity(tableName = "playlist_items", primaryKeys = ["playlistId", "position"])
data class PlaylistItem(val playlistId: Long, val position: Int, val trackId: Long)

/** [trackIds] may include songs that are no longer on the phone. They are skipped when shown. */
data class Playlist(val id: Long, val name: String, val trackIds: List<Long>)

@Dao
abstract class PlaylistDao {
    @Query("SELECT * FROM playlists")
    abstract fun lists(): Flow<List<PlaylistRow>>

    @Query("SELECT * FROM playlist_items ORDER BY playlistId, position")
    abstract fun items(): Flow<List<PlaylistItem>>

    @Insert abstract suspend fun insert(list: PlaylistRow): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    abstract suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    protected abstract suspend fun deleteRow(id: Long)

    @Query("DELETE FROM playlist_items WHERE playlistId = :id")
    protected abstract suspend fun clear(id: Long)

    @Insert protected abstract suspend fun insertItems(items: List<PlaylistItem>)

    @Transaction
    open suspend fun delete(id: Long) {
        clear(id)
        deleteRow(id)
    }

    @Transaction
    open suspend fun replace(id: Long, trackIds: List<Long>) {
        clear(id)
        trackIds.mapIndexed { i, track -> PlaylistItem(id, i, track) }.chunked(ROWS_PER_QUERY).forEach { insertItems(it) }
    }
}

/** The playlists. Every change rewrites the whole list, because lists are small. */
class Playlists(private val db: Db, private val scope: CoroutineScope) {
    val all: StateFlow<List<Playlist>> = combine(db.playlists().lists(), db.playlists().items()) { lists, items ->
        val byList = items.groupBy({ it.playlistId }, { it.trackId })
        lists.map { Playlist(it.id, it.name, byList[it.id].orEmpty()) }.sortedBy { it.name.lowercase() }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun create(name: String, trackIds: List<Long> = emptyList(), then: (Long) -> Unit = {}) = scope.launch(Dispatchers.IO) {
        val id = db.playlists().insert(PlaylistRow(name = name.trim(), created = System.currentTimeMillis()))
        db.playlists().replace(id, PlaylistEdits.add(emptyList(), trackIds))
        launch(Dispatchers.Main) { then(id) }
    }

    fun set(id: Long, trackIds: List<Long>) = scope.launch(Dispatchers.IO) { db.playlists().replace(id, trackIds) }
    fun rename(id: Long, name: String) = scope.launch(Dispatchers.IO) { db.playlists().rename(id, name.trim()) }
    fun delete(id: Long) = scope.launch(Dispatchers.IO) { db.playlists().delete(id) }
}

object PlaylistEdits {
    /** Adds the [new] songs that aren't in the list yet: each song appears only once. */
    fun add(current: List<Long>, new: List<Long>): List<Long> {
        val seen = current.toMutableSet()
        return current + new.filter { seen.add(it) }
    }

    fun move(list: List<Long>, from: Int, to: Int): List<Long> =
        if (from !in list.indices || to !in list.indices) list else list.toMutableList().apply { add(to, removeAt(from)) }

    fun remove(list: List<Long>, at: Int) = list.filterIndexed { i, _ -> i != at }
}
