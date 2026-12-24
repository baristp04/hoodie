package com.hoodie.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Data access object for the favorite_places table. Owner: Person C.
 *
 * Every query takes the user's id, so one user's rows are never read as another's.
 * Rows with syncState = SYNC_PENDING_REMOVE are hidden from the UI-facing queries.
 */
@Dao
interface FavoriteDao {

    /** The favorites of [owner] shown on the saved places screen, newest first. */
    @Query(
        "SELECT * FROM favorite_places WHERE ownerId = :owner AND syncState != 2 " +
            "ORDER BY savedAt DESC, id DESC",
    )
    fun observeAll(owner: Long): Flow<List<FavoritePlaceEntity>>

    /** True while the place is a favorite of [owner] (and not waiting to be removed). */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM favorite_places " +
            "WHERE ownerId = :owner AND id = :id AND syncState != 2)",
    )
    fun observeIsFavorite(owner: Long, id: Long): Flow<Boolean>

    /** One row of [owner], including rows that wait to be removed. */
    @Query("SELECT * FROM favorite_places WHERE ownerId = :owner AND id = :id")
    suspend fun getById(owner: Long, id: Long): FavoritePlaceEntity?

    /** Rows of [owner] whose last change has not reached the server yet. */
    @Query("SELECT * FROM favorite_places WHERE ownerId = :owner AND syncState != 0")
    suspend fun getPending(owner: Long): List<FavoritePlaceEntity>

    /** Inserts a row or replaces the one with the same (ownerId, id). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: FavoritePlaceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(places: List<FavoritePlaceEntity>)

    @Query("DELETE FROM favorite_places WHERE ownerId = :owner AND id = :id")
    suspend fun delete(owner: Long, id: Long)

    /** Marks a row as known by the server, after a successful POST. */
    @Query("UPDATE favorite_places SET syncState = 0 WHERE ownerId = :owner AND id = :id")
    suspend fun markSynced(owner: Long, id: Long)

    /** Deletes the synced rows of [owner] before a fresh server list is stored. */
    @Query("DELETE FROM favorite_places WHERE ownerId = :owner AND syncState = 0")
    suspend fun deleteSynced(owner: Long)

    /**
     * Deletes the rows of every user except [owner]. Runs at login, so rows left behind by
     * an earlier user (for example a sync that was still running at logout) are removed.
     */
    @Query("DELETE FROM favorite_places WHERE ownerId != :owner")
    suspend fun deleteOthers(owner: Long)

    /** Empties the table (used when the user logs out). */
    @Query("DELETE FROM favorite_places")
    suspend fun clear()

    /**
     * Replaces the synced rows of [owner] with the fresh list from GET /favorites. Rows with
     * an unsent local change are kept as they are. One transaction, so the screen never sees
     * a half-updated table.
     */
        @Transaction
    suspend fun replaceSynced(owner: Long, fromServer: List<FavoritePlaceEntity>) {
        val pendingIds = getPending(owner).map { it.id }.toSet()
        deleteSynced(owner)
        upsertAll(fromServer.filter { it.id !in pendingIds })
    }

    /**
     * Logout: removes the rows of [owner] that the server already has. Rows with an unsent
     * change are kept, so they are sent when the same user logs in again.
     */
    @Query("DELETE FROM favorite_places WHERE ownerId = :owner AND syncState = 0")
    suspend fun deleteAllSynced(owner: Long)
}