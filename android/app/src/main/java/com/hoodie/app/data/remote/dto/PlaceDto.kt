package com.hoodie.app.data.remote.dto

import kotlinx.serialization.Serializable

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

/** Photo URL is relative to BuildConfig.API_BASE_URL, including the /uploads/ prefix. */
@Serializable
data class PhotoDto(val id: Long, val url: String)
