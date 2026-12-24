package com.hoodie.app.util

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.hoodie.app.data.remote.dto.UserDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps the JWT that the backend returns after register/login on the device.
 * Owner: Person A.
 *
 * Security level (agreed for this course project): the token is stored as plain text in
 * private SharedPreferences. Other apps cannot read that file, but it is not encrypted.
 * There is no refresh token: when the token expires (7 days) or the server rejects it,
 * the user simply logs in again.
 *
 * It is a process-wide singleton (`object`) because both the network layer (ApiClient's
 * interceptor, which runs on OkHttp threads) and the UI need the same token.
 * [init] must run once before anything else uses it; HoodieApp.onCreate() does that.
 *
 * The token is never written to the log, and neither is anything derived from it.
 */
object TokenStore {

    /** File name of the SharedPreferences (stored in the app's private data folder). */
    private const val PREFS_NAME = "hoodie_auth"
    private const val KEY_TOKEN = "jwt_token"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_USER_EMAIL = "user_email"
    private const val KEY_USER_NAME = "user_name"

    private lateinit var prefs: SharedPreferences

    // Signed-in state as an observable value. MainActivity collects it: as soon as it turns
    // false (logout, or a 401 cleared the token) the app goes back to the login screen.
    // A StateFlow always holds the latest value, so a change that happens while the screen
    // is in the background is still seen when the screen comes back.
    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    // The signed-in user, stored with the token so the profile is also readable offline.
    // Null until the server has sent it once (or when nobody is signed in).
    private val _user = MutableStateFlow<UserDto?>(null)
    val user: StateFlow<UserDto?> = _user.asStateFlow()

    /**
     * Opens the preferences file. Called from HoodieApp.onCreate(), which runs before any
     * Activity, Fragment or ViewModel, so every other method can rely on it.
     * The application context is used so no Activity is kept alive by this singleton.
     */
    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _isLoggedIn.value = getToken() != null
        _user.value = prefs.getString(KEY_USER_EMAIL, null)?.let { email ->
            UserDto(prefs.getLong(KEY_USER_ID, 0L), email, prefs.getString(KEY_USER_NAME, null).orEmpty())
        }
    }

    /** Stores the token returned by POST /auth/register or POST /auth/login. */
    fun saveToken(token: String) {
        // edit { } calls apply(): the in-memory value changes immediately (so the very next
        // request already carries it) and the file is written in the background.
        prefs.edit { putString(KEY_TOKEN, token) }
        _isLoggedIn.value = true
    }

    /** Stores the profile that belongs to the token. */
    fun saveUser(user: UserDto) {
        prefs.edit {
            putLong(KEY_USER_ID, user.id)
            putString(KEY_USER_EMAIL, user.email)
            putString(KEY_USER_NAME, user.displayName)
        }
        _user.value = user
    }

    /** The stored token, or null when the user is not signed in. */
    fun getToken(): String? = prefs.getString(KEY_TOKEN, null)

    /** Deletes the token and the profile (logout, or the server answered 401 to a protected request). */
    fun clear() {
        prefs.edit { clear() }
        _user.value = null
        _isLoggedIn.value = false
    }

    /**
     * Deletes the token only if it is still [token].
     *
     * Used by the 401 handling in ApiClient: a request that was sent with an old token may
     * come back with 401 after the user has already logged in again. Comparing first keeps
     * that late answer from deleting the new, valid token.
     */
    @Synchronized
    fun clearIfCurrent(token: String) {
        if (getToken() == token) clear()
    }
}
