package com.hoodie.models

import kotlinx.serialization.Serializable

// Request/response models for the place detail screen and for reviews.
// Owner: Person C. Contract: docs/API.md, sections "GET /places/{id}" and "Reviews".
//
// The Android app defines its own copies of these classes in
// android/.../data/remote/dto/ReviewDto.kt, so every field name here must match
// the JSON field names in docs/API.md exactly (camelCase).

/** Public view of a user (review author or place creator). Never contains the e-mail. */
@Serializable
data class AuthorDto(val id: Long, val displayName: String)

/**
 * One review. `createdAt` is ISO-8601 UTC text, e.g. "2026-12-12T09:01:44Z".
 * `comment` is null for a rating-only review.
 */
@Serializable
data class ReviewDto(
    val id: Long,
    val rating: Int,
    val comment: String?,
    val author: AuthorDto,
    val createdAt: String,
)

/** Body of POST /reviews. rating must be 1-5, comment at most 1000 characters. */
@Serializable
data class CreateReviewRequest(val rating: Int, val comment: String? = null)

/**
 * Response of GET /places/{id}. Whether the place is a favorite is not part of it:
 * Android reads that from the favorites kept in Room.
 */
@Serializable
data class PlaceDetailDto(
    val id: Long,
    val name: String,
    val description: String?,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    val createdBy: AuthorDto,
    val createdAt: String,
    val averageRating: Double?,
    val reviewCount: Int,
    val opensAt: String?,
    val closesAt: String?,
    val startsAt: String?,
    val endsAt: String?,
    val photos: List<PhotoDto>,
    val reviews: List<ReviewDto>,
)
