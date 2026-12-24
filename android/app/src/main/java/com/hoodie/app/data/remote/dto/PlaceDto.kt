package com.hoodie.app.data.remote.dto

import kotlinx.serialization.Serializable

// Owner: Person B. These models mirror backend/.../models/PlaceDto.kt and docs/API.md.
// The Android and backend projects have separate classes but share the same JSON names.

/**
 * A place in the nearby, favorite or own list. The map uses latitude and longitude to
 * position it. The server rounds the rating to one decimal place and the distance
 * to whole meters. A place without reviews or photos has a null rating or cover.
 * The other lists have a null distance because their request has no search coordinates.
 *
 * opensAt and closesAt ("HH:mm") are the daily hours of a place; startsAt and endsAt (UTC)
 * belong to an event. The default null lets the app also read answers without these fields.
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
    val opensAt: String? = null,
    val closesAt: String? = null,
    val startsAt: String? = null,
    val endsAt: String? = null,
)

/** Body of POST /places and PUT /places/{id}. The server reads the user from the login token. */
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

/** Photo URL is relative to BuildConfig.API_BASE_URL, including the /uploads/ prefix. */
@Serializable
data class PhotoDto(val id: Long, val url: String)
