package com.hoodie.app.data.remote

import com.hoodie.app.data.remote.dto.FavoriteRequest
import com.hoodie.app.data.remote.dto.PlaceDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Retrofit interface for the favorites endpoints. All of them need a JWT.
 * Owner: Person C. Contract: docs/API.md, section "Favorites".
 *
 * POST and DELETE answer 204 No Content, so they return Response<Unit>: the
 * caller checks `isSuccessful` instead of parsing a body. Paths have no leading "/"
 * so they are appended to BuildConfig.API_BASE_URL.
 */
interface FavoriteApi {

    /** The signed-in user's favorites, newest first. `distanceMeters` is always null. */
    @GET("favorites")
    suspend fun getFavorites(): List<PlaceDto>

    /** Adds a place. 204 also when it is already a favorite; 404 if the place is gone. */
    @POST("favorites")
    suspend fun addFavorite(@Body body: FavoriteRequest): Response<Unit>

    /** Removes a place. 204 also when it was not a favorite. */
    @DELETE("favorites/{placeId}")
    suspend fun removeFavorite(@Path("placeId") placeId: Long): Response<Unit>
}
