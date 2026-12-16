package com.hoodie.app.data.remote

/**
 * Retrofit interface for places, photos and reviews.
 * Owners: Person B (list, create, photos) and Person C (detail, reviews).
 * Contract: docs/API.md, sections "Mekanlar" and "Yorumlar".
 *
 * Person B pushes the first version of this file; Person C adds the detail and
 * review functions after pulling it, so the two do not edit it at the same time.
 *
 * TODO (Phase 1, Person B): declare
 *  - @GET("places") suspend fun getNearbyPlaces(
 *        @Query("lat") lat: Double, @Query("lon") lon: Double,
 *        @Query("radius") radius: Int? = null,
 *        @Query("category") category: String? = null,
 *        @Query("q") query: String? = null,
 *    ): List<PlaceDto>
 *    (Retrofit leaves out query parameters whose value is null.)
 *  - @POST("places") suspend fun createPlace(@Body body: CreatePlaceRequest): PlaceDetailDto
 *  - @Multipart @POST("places/{id}/photos") suspend fun uploadPhoto(
 *        @Path("id") placeId: Long, @Part photo: MultipartBody.Part,
 *    ): PhotoDto
 *    (The part must be named "photo": MultipartBody.Part.createFormData("photo", fileName, body).)
 *
 * TODO (Phase 1, Person C): declare
 *  - @GET("places/{id}") suspend fun getPlace(@Path("id") id: Long): PlaceDetailDto
 *  - @POST("places/{id}/reviews") suspend fun addReview(
 *        @Path("id") placeId: Long, @Body body: CreateReviewRequest,
 *    ): ReviewDto
 */
interface PlaceApi
