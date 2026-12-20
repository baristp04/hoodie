package com.hoodie.app.data.remote.dto

import kotlinx.serialization.Serializable

// Network model for the favorites endpoints.
// Owner: Person C. Contract: docs/API.md, section "Favorites".
//
// The backend defines its own copy in backend/.../models/FavoriteDto.kt.
// GET /favorites returns List<PlaceDto> (see PlaceDto.kt); POST and DELETE return
// 204 with no body, so only the request model lives here.

/** Body of POST /favorites. */
@Serializable
data class FavoriteRequest(val placeId: Long)
