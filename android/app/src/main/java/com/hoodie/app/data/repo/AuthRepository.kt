package com.hoodie.app.data.repo

import androidx.annotation.StringRes
import com.hoodie.app.R
import com.hoodie.app.data.remote.ApiClient
import com.hoodie.app.data.remote.ApiError
import com.hoodie.app.data.remote.AuthApi
import com.hoodie.app.data.remote.apiCall
import com.hoodie.app.data.remote.dto.AuthResponse
import com.hoodie.app.data.remote.dto.LoginRequest
import com.hoodie.app.data.remote.dto.RegisterRequest
import com.hoodie.app.data.remote.dto.UserDto
import com.hoodie.app.util.TokenStore

/**
 * Register, login and logout.
 * Owner: Person A.
 *
 * The repository layer hides from the ViewModels where the data comes from
 * (network or local storage), so screens only ask for results.
 *
 * After a successful register or login the token is saved in TokenStore; from then on
 * ApiClient's interceptor adds it to every request automatically. Failures are turned
 * into a string resource the screen can show directly (see [AuthResult.Failure]).
 *
 * The constructor takes its dependencies with defaults, so `AuthRepository()` works in
 * the app while a test could pass a fake API.
 */
class AuthRepository(
    private val api: AuthApi = ApiClient.authApi,
    private val tokenStore: TokenStore = TokenStore,
) {

    /** True if a token is stored, i.e. the user signed in earlier and has not logged out. */
    fun isLoggedIn(): Boolean = tokenStore.getToken() != null

    /** POST /auth/login. On success the token is stored and the user is returned. */
    suspend fun login(email: String, password: String): AuthResult =
        authenticate(isLogin = true) {
            api.login(LoginRequest(email = email, password = password))
        }

    /** POST /auth/register. On success the new user is already signed in (token stored). */
    suspend fun register(email: String, password: String, displayName: String): AuthResult =
        authenticate(isLogin = false) {
            api.register(RegisterRequest(email = email, password = password, displayName = displayName))
        }

    /**
     * Asks the server whether the stored token is still accepted (GET /auth/me).
     * MainActivity calls it once when the app starts with a stored token.
     *
     * - 200: the user stays signed in and the stored profile is refreshed.
     * - 401: ApiClient's interceptor has already deleted the token, which sends the user
     *   to the login screen.
     * - 404: the token is valid but its user was deleted from the database, so the token
     *   is useless; it is deleted here.
     * - Network error: the user stays signed in. Being offline is not a reason to log out,
     *   and the next request will check the token again.
     */
    suspend fun checkSession() {
        if (!isLoggedIn()) return
        val token = tokenStore.getToken()
        apiCall { api.me() }
            // The user may have logged out while the request was running.
            .onSuccess { user -> if (tokenStore.getToken() == token) tokenStore.saveUser(user) }
            .onFailure { error -> if (error is ApiError.Http && error.code == 404) tokenStore.clear() }
    }

    /**
     * Deletes the stored token. TokenStore.isLoggedIn turns false, and MainActivity reacts
     * to that by showing the login screen with an empty back stack.
     * (The backend keeps no sessions, so there is no logout request to send.)
     */
    fun logout() {
        tokenStore.clear()
    }

    /** Shared part of login and register: call the API, store the token, map errors. */
    private suspend fun authenticate(isLogin: Boolean, call: suspend () -> AuthResponse): AuthResult =
        apiCall { call() }.fold(
            onSuccess = { response ->
                tokenStore.saveToken(response.token)
                tokenStore.saveUser(response.user)
                AuthResult.Success(response.user)
            },
            onFailure = { error ->
                AuthResult.Failure(messageFor(error as ApiError, isLogin))
            },
        )

    /**
     * Picks the Turkish message for a failed register/login. As docs/API.md says, the
     * server's English `error` text is for developers and is not shown; the status code
     * decides the message. The screen already checks empty fields and the password length
     * before sending, so a 400 here is rare (e.g. an e-mail the server considers invalid).
     */
    @StringRes
    private fun messageFor(error: ApiError, isLogin: Boolean): Int = when (error) {
        is ApiError.Network -> R.string.auth_error_network
        is ApiError.Http -> when {
            // At login, 401 means a wrong e-mail or password. It does NOT mean an expired
            // session here, so the token is not touched (ApiClient skips these endpoints too).
            error.code == 401 && isLogin -> R.string.auth_error_invalid_credentials
            error.code == 409 -> R.string.auth_error_email_taken
            error.code == 400 -> R.string.auth_error_invalid_input
            error.code >= 500 -> R.string.auth_error_server
            else -> R.string.auth_error_unknown
        }
        is ApiError.Unexpected -> R.string.auth_error_unknown
    }
}

/** Outcome of a register or login attempt, ready for the screen. */
sealed interface AuthResult {
    /** Signed in; the token is already stored. */
    data class Success(val user: UserDto) : AuthResult

    /** Failed; [messageRes] is a string resource that can be shown as is. */
    data class Failure(@StringRes val messageRes: Int) : AuthResult
}
