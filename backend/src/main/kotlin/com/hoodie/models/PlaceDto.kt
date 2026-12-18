package com.hoodie.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// Owner: Person B. Keep field names and types in sync with docs/API.md and
// android/.../data/remote/dto/PlaceDto.kt, since the Gradle projects are independent.

/**
 * One place in GET /places or GET /favorites. Coordinates use WGS84. The rating
 * is null until the first review, and the cover is a relative upload URL or null.
 * A nearby search supplies distance in whole meters, while favorites have no search
 * location and therefore use null for distanceMeters.
 */
@Serializable
data class PlaceDto(
    val id: Long,
    val name: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    val averageRating: Double?,
    val reviewCount: Int,
    val coverPhotoUrl: String?,
    val distanceMeters: Int?,
)

/**
 * Body of POST /places. The creator is obtained from the authenticated user.
 * Optional description and address may be omitted or sent as null.
 */
@Serializable
data class CreatePlaceRequest(
    val name: String,
    val description: String? = null,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val address: String? = null,
)

/**
 * Response of POST /places. Its JSON has the exact PlaceDetailDto shape specified
 * in docs/API.md. A newly inserted place has no reviews or photos, so the review
 * collection only needs to represent an empty JSON array here. Person C owns the
 * typed place-detail and review models used by the detail and review endpoints.
 * None of the nullable response fields have defaults, so serialization includes them.
 */
@Serializable
data class CreatedPlaceDto(
    val id: Long,
    val name: String,
    val description: String?,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    val createdBy: Creator,
    val createdAt: String,
    val averageRating: Double?,
    val reviewCount: Int,
    val photos: List<PhotoDto>,
    val reviews: List<JsonObject>,
) {
    /** Public creator information; e-mail, password and token never enter the response. */
    @Serializable
    data class Creator(val id: Long, val displayName: String)
}

/** An uploaded photo, returned by the upload endpoint and included in place details. */
@Serializable
data class PhotoDto(val id: Long, val url: String)
