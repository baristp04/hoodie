package com.hoodie.models

import kotlinx.serialization.Serializable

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

/** An uploaded photo, returned by the upload endpoint and included in place details. */
@Serializable
data class PhotoDto(val id: Long, val url: String)
