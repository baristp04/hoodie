package com.hoodie.app.data.remote

/**
 * Singleton that builds the Retrofit and OkHttp clients and exposes one
 * Retrofit interface per feature (AuthApi, PlaceApi, FavoriteApi).
 * Owner: Person A. Contract: docs/API.md.
 *
 * TODO (Phase 1-2): build it like this:
 *  1. A kotlinx.serialization instance: Json { ignoreUnknownKeys = true }, so new
 *     fields added by the backend do not crash older app builds.
 *  2. An OkHttpClient with an Interceptor that adds the JWT from TokenStore as an
 *     "Authorization: Bearer <token>" header to every request (skip it when there is no token).
 *  3. Retrofit.Builder()
 *       .baseUrl(BuildConfig.API_BASE_URL)
 *       .client(okHttpClient)
 *       .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
 *  4. One property per interface, all sharing the same Retrofit instance:
 *       val authApi: AuthApi = retrofit.create(AuthApi::class.java)
 *       val placeApi: PlaceApi = retrofit.create(PlaceApi::class.java)
 *       val favoriteApi: FavoriteApi = retrofit.create(FavoriteApi::class.java)
 */
object ApiClient
