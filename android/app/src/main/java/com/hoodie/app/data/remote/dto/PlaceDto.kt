package com.hoodie.app.data.remote.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// Owner: Person B. These models mirror backend/.../models/PlaceDto.kt and docs/API.md.
// The Android and backend projects have separate classes but share the same JSON names.

/**
 * A place in the nearby or favorite list. The map uses latitude and longitude to
 * position it. The server rounds the rating to one decimal place and the distance
 * to whole meters. A place without reviews or photos has a null rating or cover.
 * Favorites have a null distance because the request has no search coordinates.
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

/** Body of POST /places. The server determines the creator from the login token. */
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
 * The full JSON response of POST /places, matching the backend CreatedPlaceDto and
 * the PlaceDetailDto contract. The new ID can be used for subsequent photo uploads.
 * Reviews are always empty on creation; Person C's detail models represent reviews
 * with their typed fields when the detail endpoint is implemented.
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
    /** The server returns only the creator's public ID and display name. */
    @Serializable
    data class Creator(val id: Long, val displayName: String)
}

/** Photo URL is relative to BuildConfig.API_BASE_URL, including the /uploads/ prefix. */
@Serializable
data class PhotoDto(val id: Long, val url: String)
