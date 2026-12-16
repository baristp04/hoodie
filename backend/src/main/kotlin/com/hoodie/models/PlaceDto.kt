package com.hoodie.models

// Request/response models for listing places, creating a place and uploading photos.
// Owner: Person B. Contract: docs/API.md, section "Mekanlar".
//
// The Android app defines its own copies of these classes in
// android/.../data/remote/dto/PlaceDto.kt, so every field name here must match
// the JSON field names in docs/API.md exactly (camelCase).
//
// TODO (Phase 1): write these as @Serializable data classes:
//   PlaceDto(
//       id: Long, name: String, category: String,
//       latitude: Double, longitude: Double, address: String?,
//       averageRating: Double?,   // null when the place has no reviews; rounded to 1 decimal
//       reviewCount: Int,
//       coverPhotoUrl: String?,   // first uploaded photo as "/uploads/<file>", or null
//       distanceMeters: Int?,     // null in lists without a search location (GET /favorites)
//   )
//       One item of GET /places and GET /favorites.
//   CreatePlaceRequest(
//       name: String, description: String?, category: String,
//       latitude: Double, longitude: Double, address: String?,
//   )
//       Body of POST /places. The creator comes from the JWT, never from the body.
//   PhotoDto(id: Long, url: String)
//       Response of POST /places/{id}/photos; also used inside PlaceDetailDto.
//
// Allowed category values: cafe, restaurant, park, museum, school, other.
