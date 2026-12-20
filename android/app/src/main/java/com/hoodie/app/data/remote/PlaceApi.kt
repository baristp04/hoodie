package com.hoodie.app.data.remote

import com.hoodie.app.data.remote.dto.CreatePlaceRequest
import com.hoodie.app.data.remote.dto.CreateReviewRequest
import com.hoodie.app.data.remote.dto.PhotoDto
import com.hoodie.app.data.remote.dto.PlaceDetailDto
import com.hoodie.app.data.remote.dto.PlaceDto
import com.hoodie.app.data.remote.dto.ReviewDto
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit interface for places, photos and reviews.
 * Owners: Person B (list, create, photos) and Person C (detail, reviews).
 * Contract: docs/API.md, sections "Places" and "Reviews".
 */
interface PlaceApi {

    /**
     * Public GET /places. Retrofit omits null query parameters, letting the server
     * apply its default 2000-meter radius and return all categories when appropriate.
     * The server returns at most 100 places, nearest first, and an empty list if
     * none match. Invalid search parameters produce HTTP 400.
     */
    @GET("places")
    suspend fun getNearbyPlaces(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("radius") radius: Int? = null,
        @Query("category") category: String? = null,
        @Query("q") query: String? = null,
    ): List<PlaceDto>

    /**
     * Protected POST /places. The shared interceptor supplies the user's token.
     * A successful request returns HTTP 201 with the same detail model as GET /places/{id}.
     * The server validates the fields and returns 400 or 401 when appropriate.
     */
    @POST("places")
    suspend fun createPlace(@Body body: CreatePlaceRequest): PlaceDetailDto

    /** Protected multipart upload. The repository builds the single photo part. */
    @Multipart
    @POST("places/{id}/photos")
    suspend fun uploadPhoto(@Path("id") placeId: Long, @Part photo: MultipartBody.Part): PhotoDto

    /** Person C: details of one place with its photos and reviews (public endpoint). */
    @GET("places/{id}")
    suspend fun getPlace(@Path("id") placeId: Long): PlaceDetailDto

    /** Person C: protected. Adds a review; the author is taken from the token. */
    @POST("places/{id}/reviews")
    suspend fun addReview(@Path("id") placeId: Long, @Body body: CreateReviewRequest): ReviewDto
}
