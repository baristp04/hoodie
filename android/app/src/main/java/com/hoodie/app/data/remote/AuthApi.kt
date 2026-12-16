package com.hoodie.app.data.remote

/**
 * Retrofit interface for the authentication endpoints.
 * Owner: Person A. Contract: docs/API.md, section "Kimlik doğrulama".
 *
 * Retrofit generates the implementation at runtime; ApiClient creates it with
 * `retrofit.create(AuthApi::class.java)`. Each endpoint is a `suspend fun`,
 * so it can be called from a ViewModel coroutine without blocking the UI thread.
 *
 * These two endpoints are public: the Bearer header added by the interceptor is
 * ignored by the server here.
 *
 * TODO (Phase 1): declare
 *  - @POST("auth/register") suspend fun register(@Body body: RegisterRequest): AuthResponse
 *  - @POST("auth/login")    suspend fun login(@Body body: LoginRequest): AuthResponse
 */
interface AuthApi
