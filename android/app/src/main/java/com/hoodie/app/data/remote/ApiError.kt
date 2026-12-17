package com.hoodie.app.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException

/**
 * Shared error handling for API calls. Owner: Person A; used by every repository.
 *
 * Retrofit's suspend functions either return the parsed body or throw:
 *  - retrofit2.HttpException when the server answered with a non-2xx status,
 *  - IOException when the server could not be reached (no network, server down, timeout),
 *  - SerializationException when the JSON did not match the DTO.
 * [apiCall] catches these and returns a Result whose failure is always an [ApiError],
 * so repositories and ViewModels only have to handle one type.
 */

/** Error body sent by the backend for every failed request: {"error": "..."} (docs/API.md). */
@Serializable
data class ErrorResponse(val error: String)

/** Why an API call failed. */
sealed class ApiError(message: String?, cause: Throwable? = null) : Exception(message, cause) {

    /**
     * The server answered with a non-2xx [code]. [serverMessage] is the `error` field of
     * the body (an English text meant for developers), or null if the body had none.
     * Per docs/API.md the app does not show [serverMessage] to the user; it picks a
     * Turkish text from strings.xml based on [code] (and the endpoint).
     */
    class Http(val code: Int, val serverMessage: String?) :
        ApiError("HTTP $code: ${serverMessage ?: "no error message"}")

    /** The server could not be reached (no connection, server not running, timeout). */
    class Network(cause: IOException) : ApiError("Network error", cause)

    /** Anything else, e.g. a response that does not match the DTO. */
    class Unexpected(cause: Throwable) : ApiError("Unexpected error", cause)
}

/**
 * Runs one API call and wraps its outcome in a Result.
 *
 *     val result = apiCall { ApiClient.authApi.login(LoginRequest(email, password)) }
 *     result.onSuccess { response -> ... }
 *           .onFailure { error -> (error as ApiError) ... }
 *
 * CancellationException is rethrown on purpose: it means the coroutine was cancelled
 * (e.g. the user left the screen), and swallowing it would break coroutine cancellation.
 */
suspend fun <T> apiCall(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        Result.failure(ApiError.Http(e.code(), readServerMessage(e)))
    } catch (e: IOException) {
        Result.failure(ApiError.Network(e))
    } catch (e: SerializationException) {
        Result.failure(ApiError.Unexpected(e))
    }

/**
 * Reads the `error` field from a failed response's body. Returns null if the body is
 * missing or is not the expected JSON (e.g. an HTML page from a proxy), so that a broken
 * error body never hides the status code itself.
 */
private fun readServerMessage(e: HttpException): String? =
    try {
        e.response()?.errorBody()?.string()?.let { body ->
            ApiClient.json.decodeFromString<ErrorResponse>(body).error
        }
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IOException) {
        null
    }
