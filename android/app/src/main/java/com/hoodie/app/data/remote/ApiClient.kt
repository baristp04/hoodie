package com.hoodie.app.data.remote

import com.hoodie.app.BuildConfig
import com.hoodie.app.util.TokenStore
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Singleton that builds the Retrofit and OkHttp clients and exposes one
 * Retrofit interface per feature (AuthApi, PlaceApi, FavoriteApi).
 * Owner: Person A. Contract: docs/API.md.
 *
 * Every repository uses the APIs from here, so they all share one OkHttpClient (one
 * connection pool) and one authentication interceptor. Nobody has to add the
 * Authorization header by hand: if a token is stored, it is attached to every request.
 */
object ApiClient {

    /**
     * JSON settings shared by every request and response.
     * - ignoreUnknownKeys: a field the backend adds later does not crash an older app build.
     * - explicitNulls = false: a nullable DTO property may be missing from the JSON and is
     *   then read as null (the backend always sends nulls explicitly, see docs/API.md).
     */
    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    /**
     * Adds `Authorization: Bearer <token>` to every request when a token is stored.
     *
     * The token is read from TokenStore at the moment the request is sent, so a token saved
     * right after login is used by the very next request, and after logout no header is sent.
     * Public endpoints (/auth/register, /auth/login, GET /places ...) simply ignore the header.
     *
     * The header value is never logged. If an HTTP logging interceptor is ever added for
     * debugging, it must hide this header (HttpLoggingInterceptor.redactHeader("Authorization")).
     */
    private class AuthInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val token = TokenStore.getToken()
            val request = if (token == null) {
                chain.request()
            } else {
                chain.request().newBuilder()
                    .header("Authorization", "Bearer $token")
                    .build()
            }
            return chain.proceed(request)
        }
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(AuthInterceptor())
        .build()

    /**
     * The server address comes from BuildConfig.API_BASE_URL (app/build.gradle.kts), so it
     * is not written in the code. It must end with "/" and the paths in the API interfaces
     * must not start with "/", otherwise Retrofit drops part of the base URL.
     */
    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    // One property per feature interface, all sharing the Retrofit instance above.
    // Retrofit generates the implementations at runtime.
    val authApi: AuthApi = retrofit.create(AuthApi::class.java)
    val placeApi: PlaceApi = retrofit.create(PlaceApi::class.java)
    val favoriteApi: FavoriteApi = retrofit.create(FavoriteApi::class.java)
}
