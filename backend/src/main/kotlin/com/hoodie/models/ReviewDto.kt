package com.hoodie.models

// Request/response models for the place detail screen and for reviews.
// Owner: Person C. Contract: docs/API.md, sections "GET /places/{id}" and "Yorumlar".
//
// The Android app defines its own copies of these classes in
// android/.../data/remote/dto/ReviewDto.kt, so every field name here must match
// the JSON field names in docs/API.md exactly (camelCase).
//
// TODO (Phase 1): write these as @Serializable data classes:
//   AuthorDto(id: Long, displayName: String)
//       Public view of a user: used for a review's author and a place's creator.
//       Must not contain the e-mail address.
//   ReviewDto(id: Long, rating: Int, comment: String?, author: AuthorDto, createdAt: String)
//       createdAt is ISO-8601 UTC text, e.g. "2026-12-12T09:01:44Z".
//       Returned by POST /places/{id}/reviews and listed in PlaceDetailDto.
//   CreateReviewRequest(rating: Int, comment: String?)
//       Body of POST /places/{id}/reviews. rating 1-5, comment at most 1000 characters.
//   PlaceDetailDto(
//       id: Long, name: String, description: String?, category: String,
//       latitude: Double, longitude: Double, address: String?,
//       createdBy: AuthorDto, createdAt: String,
//       averageRating: Double?, reviewCount: Int,
//       photos: List<PhotoDto>,    // upload order; PhotoDto is defined in PlaceDto.kt
//       reviews: List<ReviewDto>,  // newest first
//   )
//       Response of GET /places/{id} and of POST /places.
