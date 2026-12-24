package com.hoodie.app.data.remote.dto

import kotlinx.serialization.Serializable

// Network models for the place detail screen and for reviews.
// Owner: Person C. Contract: docs/API.md, sections "GET /places/{id}" and "Reviews".
//
// The backend defines its own copies in backend/.../models/ReviewDto.kt. Property names
// must match the JSON field names in docs/API.md exactly.

/** Public view of a user (review author or place creator). */
@Serializable
data class AuthorDto(val id: Long, val displayName: String)

/** One review. `createdAt` is ISO-8601 UTC text; the adapter formats it for display. */
@Serializable
data class ReviewDto(
    val id: Long,
    val rating: Int,
    val comment: String?,
    val author: AuthorDto,
    val createdAt: String,
)

/** Body of POST /places/{id}/reviews. rating is 1-5, comment at most 1000 characters. */
@Serializable
data class CreateReviewRequest(val rating: Int, val comment: String? = null)

/**
 * Response of GET /places/{id}. Whether the place is a favorite is not part of it:
 * that is read from Room (FavoriteDao).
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
    val photos: List<PhotoDto>,
    val reviews: List<ReviewDto>,
    val opensAt: String? = null,
    val closesAt: String? = null,
    val startsAt: String? = null,
    val endsAt: String? = null,
)
