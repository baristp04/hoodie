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

    /**
     * Deletes a row, but only while it is still in [syncState].
     *
     * Called when the server has answered. The user may have tapped the heart again while the
     * request was running; the row then has a newer state that still has to be sent.
     */
    @Query("DELETE FROM favorite_places WHERE ownerId = :owner AND id = :id AND syncState = :syncState")
    suspend fun deleteIfState(owner: Long, id: Long, syncState: Int)

    /**
     * Marks an added row as known by the server, after a successful POST. Only a row that still
     * waits to be added (syncState = 1) changes, for the same reason as in [deleteIfState].
     */
    @Query("UPDATE favorite_places SET syncState = 0 WHERE ownerId = :owner AND id = :id AND syncState = 1")
    suspend fun markAdded(owner: Long, id: Long)

    /** Deletes the synced rows of [owner] before a fresh server list is stored. */
    @Query("DELETE FROM favorite_places WHERE ownerId = :owner AND syncState = 0")
    suspend fun deleteSynced(owner: Long)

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
}
