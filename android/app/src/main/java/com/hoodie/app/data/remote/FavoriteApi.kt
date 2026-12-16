package com.hoodie.app.data.remote

/**
 * Retrofit interface for the favorites endpoints. All of them need a JWT.
 * Owner: Person C. Contract: docs/API.md, section "Favoriler".
 *
 * POST and DELETE answer 204 No Content, so they return Response<Unit>: the
 * caller checks `isSuccessful` instead of parsing a body.
 *
 * TODO (Phase 1): declare
 *  - @GET("favorites") suspend fun getFavorites(): List<PlaceDto>
 *  - @POST("favorites") suspend fun addFavorite(@Body body: FavoriteRequest): Response<Unit>
 *  - @DELETE("favorites/{placeId}") suspend fun removeFavorite(@Path("placeId") placeId: Long): Response<Unit>
 */
interface FavoriteApi
