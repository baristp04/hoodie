package com.hoodie.app.data.local

import androidx.room.Entity
import com.hoodie.app.data.remote.dto.PlaceDto

/**
 * Local copy of a favorite place, so the saved places screen also works offline.
 * Owner: Person C.
 *
 * The primary key is (ownerId, id): the same place can be stored once per user, so one
 * user's rows are never overwritten by another user's, and never shown to them.
 *
 * [syncState] tells whether the server already knows about the user's last action on this
 * place (see the SYNC_* constants below).
 */
@Entity(tableName = "favorite_places", primaryKeys = ["ownerId", "id"])
data class FavoritePlaceEntity(
    val id: Long,
    /** The user this row belongs to (the "userId" claim of the token). */
    val ownerId: Long = 0L,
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
    /** Opening hours of a place or dates of an event, as in PlaceDto. */
    val opensAt: String? = null,
    val closesAt: String? = null,
    val startsAt: String? = null,
    val endsAt: String? = null,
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

/** Converts a PlaceDto (from GET /favorites) to a row for [ownerId]. */
fun PlaceDto.toEntity(
    savedAt: Long,
    ownerId: Long = 0L,
    syncState: Int = FavoritePlaceEntity.SYNC_SYNCED,
) = FavoritePlaceEntity(
    id = id,
    ownerId = ownerId,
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
    opensAt = opensAt,
    closesAt = closesAt,
    startsAt = startsAt,
    endsAt = endsAt,
)
