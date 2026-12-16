package com.hoodie.models

// Request models for the favorites endpoints.
// Owner: Person C. Contract: docs/API.md, section "Favoriler".
//
// The Android app defines its own copy in android/.../data/remote/dto/FavoriteDto.kt,
// so the field name must match docs/API.md exactly.
//
// GET /favorites answers with a list of PlaceDto (see PlaceDto.kt), and
// POST /favorites and DELETE /favorites/{placeId} answer 204 with no body,
// so a request model is the only class this file needs.
//
// TODO (Phase 1): write this as a @Serializable data class:
//   FavoriteRequest(placeId: Long)
//       Body of POST /favorites.
