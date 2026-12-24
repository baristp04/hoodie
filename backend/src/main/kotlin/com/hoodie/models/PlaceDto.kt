package com.hoodie.models

import kotlinx.serialization.Serializable

// Owner: Person B. Keep field names and types in sync with docs/API.md and
// android/.../data/remote/dto/PlaceDto.kt, since the Gradle projects are independent.

/**
 * One place in GET /places, GET /places/mine or GET /favorites. Coordinates use WGS84. The rating
 * is null until the first review, and the cover is a relative upload URL or null.
 * A nearby search supplies distance in whole meters; the other lists have no search
 * location and therefore use null for distanceMeters.
 *
 * opensAt and closesAt ("HH:mm") are the daily opening hours of a place; startsAt and endsAt
 * (ISO-8601 UTC) belong to an event. See PlaceSchedule.kt for the rules.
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
    val opensAt: String?,
    val closesAt: String?,
    val startsAt: String?,
    val endsAt: String?,
)

/**
 * Body of POST /places and PUT /places/{id}. The creator is obtained from the authenticated
 * user. Every field with a default may be omitted or sent as null.
 */
@Serializable
data class PlaceRequest(
    val name: String,
    val description: String? = null,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val address: String? = null,
    val opensAt: String? = null,
    val closesAt: String? = null,
    val startsAt: String? = null,
    val endsAt: String? = null,
)

/** An uploaded photo, returned by the upload endpoint and included in place details. */
@Serializable
data class PhotoDto(val id: Long, val url: String)
