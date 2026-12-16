package com.hoodie.app.data.remote.dto

// Network models for listing places, creating a place and uploading photos.
// Owner: Person B. Contract: docs/API.md, section "Mekanlar".
//
// The backend defines its own copies in backend/.../models/PlaceDto.kt. Property names
// must match the JSON field names in docs/API.md exactly (or be mapped with @SerialName).
//
// TODO (Phase 1): write these as @Serializable data classes:
//   PlaceDto(
//       id: Long, name: String, category: String,
//       latitude: Double, longitude: Double, address: String?,
//       averageRating: Double?,   // null when the place has no reviews
//       reviewCount: Int,
//       coverPhotoUrl: String?,   // relative "/uploads/<file>"; join with BuildConfig.API_BASE_URL
//       distanceMeters: Int?,     // null in GET /favorites
//   )
//   CreatePlaceRequest(
//       name: String, description: String?, category: String,
//       latitude: Double, longitude: Double, address: String?,
//   )
//   PhotoDto(id: Long, url: String)
//
// Allowed category values: cafe, restaurant, park, museum, school, other.
