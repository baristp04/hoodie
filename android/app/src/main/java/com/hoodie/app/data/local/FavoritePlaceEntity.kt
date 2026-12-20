package com.hoodie.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hoodie.app.data.remote.dto.PlaceDto

/**
 * Local copy of a favorite place, so the saved places screen also works offline.
 * Room builds the "favorite_places" table from this class. Owner: Person C.
 *
 * The primary key is the same as the backend place id (places.id).
 *
 * [syncState] tells whether the server already knows about the user's last action on this
 * place (see the SYNC_* constants below). This is what makes offline use possible: a change
 * made without a connection is stored here first and sent to the server later.
 */
@Entity(tableName = "favorite_places")
data class FavoritePlaceEntity(
    @PrimaryKey val id: Long,
    val name: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    val averageRating: Double?,
    val reviewCount: Int,
    val coverPhotoUrl: String?,
    /** Sort key: epoch milliseconds, larger = added more recently. */
    val savedAt: Long,
    /** One of SYNC_SYNCED, SYNC_PENDING_ADD, SYNC_PENDING_REMOVE. */
    val syncState: Int = SYNC_SYNCED,
) {
    companion object {
        /** The server has the same state as this row. */
        const val SYNC_SYNCED = 0

        /** The user added the favorite offline; POST /favorites still has to be sent. */
        const val SYNC_PENDING_ADD = 1

        /**
         * The user removed the favorite offline; DELETE /favorites/{id} still has to be sent.
         * The row is kept (hidden from the lists) until the server confirms the removal.
         */
        const val SYNC_PENDING_REMOVE = 2
    }
}

/** Converts a PlaceDto (from GET /favorites) to a row that is in sync with the server. */
fun PlaceDto.toEntity(savedAt: Long, syncState: Int = FavoritePlaceEntity.SYNC_SYNCED) = FavoritePlaceEntity(
    id = id,
    name = name,
    category = category,
    latitude = latitude,
    longitude = longitude,
    address = address,
    averageRating = averageRating,
    reviewCount = reviewCount,
    coverPhotoUrl = coverPhotoUrl,
    savedAt = savedAt,
    syncState = syncState,
)
