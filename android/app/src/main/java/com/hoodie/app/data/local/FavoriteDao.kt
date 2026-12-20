package com.hoodie.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Data access object (DAO) for the favorite_places table. Owner: Person C.
 * Room generates the implementation of this interface at build time (KSP).
 *
 * Rows with syncState = SYNC_PENDING_REMOVE are "deleted but not yet confirmed by the
 * server", so every query that feeds the UI leaves them out.
 */
@Dao
interface FavoriteDao {

    /** The favorites shown on the saved places screen, newest first. Updates automatically. */
    @Query("SELECT * FROM favorite_places WHERE syncState != 2 ORDER BY savedAt DESC, id DESC")
    fun observeAll(): Flow<List<FavoritePlaceEntity>>

    /** True while the place is a favorite (and not waiting to be removed). */
    @Query("SELECT EXISTS(SELECT 1 FROM favorite_places WHERE id = :id AND syncState != 2)")
    fun observeIsFavorite(id: Long): Flow<Boolean>

    /** One row by id, including rows that wait to be removed. */
    @Query("SELECT * FROM favorite_places WHERE id = :id")
    suspend fun getById(id: Long): FavoritePlaceEntity?

    /** Rows whose last change has not reached the server yet (syncState is not SYNCED). */
    @Query("SELECT * FROM favorite_places WHERE syncState != 0")
    suspend fun getPending(): List<FavoritePlaceEntity>

    /** Inserts a row or replaces the one with the same id. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: FavoritePlaceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(places: List<FavoritePlaceEntity>)

    @Query("DELETE FROM favorite_places WHERE id = :id")
    suspend fun delete(id: Long)

    /** Marks a row as known by the server, after a successful POST or DELETE. */
    @Query("UPDATE favorite_places SET syncState = 0 WHERE id = :id")
    suspend fun markSynced(id: Long)

    /** Deletes every row that matches the server (used before storing a fresh server list). */
    @Query("DELETE FROM favorite_places WHERE syncState = 0")
    suspend fun deleteSynced()

    /** Empties the table (used when the user logs out). */
    @Query("DELETE FROM favorite_places")
    suspend fun clear()

    /**
     * Replaces everything that matches the server with the fresh list from GET /favorites.
     * Rows with an unsent local change are kept, and so is their local state: the server
     * list is ignored for those ids. Runs as one transaction, so the screen never sees a
     * half-updated table (for example an empty list between the delete and the insert).
     */
    @Transaction
    suspend fun replaceSynced(fromServer: List<FavoritePlaceEntity>) {
        val pendingIds = getPending().map { it.id }.toSet()
        deleteSynced()
        upsertAll(fromServer.filter { it.id !in pendingIds })
    }
}
