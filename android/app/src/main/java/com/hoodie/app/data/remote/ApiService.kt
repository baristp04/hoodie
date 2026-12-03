package com.hoodie.app.data.remote

/**
 * Backend REST API'sinin Retrofit arayüzü. Sözleşme: docs/API.md
 *
 * Her endpoint bir `suspend fun` olarak tanımlanır, örn.:
 *   @POST("auth/login") suspend fun login(@Body body: LoginRequest): AuthResponse
 *
 * TODO: Tanımlanacak endpoint'ler:
 *  - POST   auth/register
 *  - POST   auth/login
 *  - GET    places?lat&lon&radius&category&q
 *  - GET    places/{id}
 *  - POST   places
 *  - POST   places/{id}/photos   (Multipart)
 *  - POST   places/{id}/reviews
 *  - GET / POST / DELETE favorites
 */
interface ApiService
