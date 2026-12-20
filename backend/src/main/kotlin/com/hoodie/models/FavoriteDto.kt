package com.hoodie.models

import kotlinx.serialization.Serializable

// Request models for the favorites endpoints.
// Owner: Person C. Contract: docs/API.md, section "Favorites".
//
// The Android app defines its own copy in android/.../data/remote/dto/FavoriteDto.kt,
// so the field name must match docs/API.md exactly.
//
// GET /favorites answers with a list of PlaceDto (see PlaceDto.kt), and
// POST /favorites and DELETE /favorites/{placeId} answer 204 with no body,
// so a request model is the only class this file needs.

/** Body of POST /favorites. `placeId` has no default, so a missing field gives a 400. */
@Serializable
data class FavoriteRequest(val placeId: Long)
