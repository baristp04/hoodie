package com.hoodie.app.data.remote

import com.hoodie.app.data.remote.dto.AuthResponse
import com.hoodie.app.data.remote.dto.LoginRequest
import com.hoodie.app.data.remote.dto.RegisterRequest
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Retrofit interface for the authentication endpoints.
 * Owner: Person A. Contract: docs/API.md, section "Authentication".
 *
 * Retrofit generates the implementation at runtime; ApiClient creates it with
 * `retrofit.create(AuthApi::class.java)`. Each endpoint is a `suspend fun`,
 * so it can be called from a ViewModel coroutine without blocking the UI thread.
 *
 * A non-2xx answer (400, 401, 409 ...) makes the call throw retrofit2.HttpException;
 * a connection problem throws an IOException. AuthRepository turns both into a message
 * for the screen with apiCall { } (see ApiError.kt).
 *
 * Paths have no leading "/" so they are appended to BuildConfig.API_BASE_URL.
 * These two endpoints are public: the Bearer header added by the interceptor is
 * ignored by the server here.
 */
interface AuthApi {

    /** POST /auth/register → 201 AuthResponse; 400 invalid field, 409 e-mail already registered. */
    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    /** POST /auth/login → 200 AuthResponse; 400 missing field, 401 wrong e-mail or password. */
    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse
}
