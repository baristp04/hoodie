package com.hoodie.app.data.remote.dto

// Network models for the place detail screen and for reviews.
// Owner: Person C. Contract: docs/API.md, sections "GET /places/{id}" and "Yorumlar".
//
// The backend defines its own copies in backend/.../models/ReviewDto.kt. Property names
// must match the JSON field names in docs/API.md exactly (or be mapped with @SerialName).
//
// TODO (Phase 1): write these as @Serializable data classes:
//   AuthorDto(id: Long, displayName: String)
//   ReviewDto(id: Long, rating: Int, comment: String?, author: AuthorDto, createdAt: String)
//       createdAt is ISO-8601 UTC text; format it for display in the adapter.
//   CreateReviewRequest(rating: Int, comment: String?)
//   PlaceDetailDto(
//       id: Long, name: String, description: String?, category: String,
//       latitude: Double, longitude: Double, address: String?,
//       createdBy: AuthorDto, createdAt: String,
//       averageRating: Double?, reviewCount: Int,
//       photos: List<PhotoDto>,    // PhotoDto is defined in PlaceDto.kt
//       reviews: List<ReviewDto>,  // newest first
//   )
//
// Whether the place is a favorite is not part of PlaceDetailDto:
// read it from Room (FavoriteDao).
