package com.hoodie.app.ui.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hoodie.app.R
import com.hoodie.app.data.repo.AuthRepository
import com.hoodie.app.data.repo.AuthResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Minimum password length; the same rule the backend enforces (docs/API.md). */
private const val MIN_PASSWORD_LENGTH = 6

/** Maximum display name length; the same rule the backend enforces (docs/API.md). */
private const val MAX_DISPLAY_NAME_LENGTH = 100

/**
 * Everything the login/register screen shows, in one immutable object.
 *
 * Error fields hold string resource ids (null = no error), so the ViewModel never needs a
 * Context and every text comes from strings.xml.
 */
data class AuthUiState(
    /** true = login form, false = register form (adds the display name field). */
    val isLoginMode: Boolean = true,
    /** A request is running: the button is disabled and the progress indicator is shown. */
    val isLoading: Boolean = false,
    @StringRes val emailError: Int? = null,
    @StringRes val passwordError: Int? = null,
    @StringRes val displayNameError: Int? = null,
    /** Error from the server or the network, shown below the form. */
    @StringRes val formError: Int? = null,
    /** Set once register/login succeeded; the fragment then navigates to the explore screen. */
    val isSignedIn: Boolean = false,
)

/**
 * Holds the state of AuthFragment. A ViewModel survives screen rotation, so a running
 * request and the shown errors are not lost when the device is turned.
 * (The texts typed into the fields are restored by the EditText views themselves.)
 *
 * The constructor parameter has a default value, so the default `by viewModels()` factory
 * can create it without a custom factory.
 */
class AuthViewModel(
    private val repository: AuthRepository = AuthRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    /** Switches between the login and the register form and clears old errors. */
    fun toggleMode() {
        _state.update { AuthUiState(isLoginMode = !it.isLoginMode) }
    }

    /** Called when the user edits a field: its error message is no longer relevant. */
    fun clearErrors() {
        _state.update { it.copy(emailError = null, passwordError = null, displayNameError = null, formError = null) }
    }

    /**
     * Validates the input and, if it is fine, calls login or register.
     *
     * The checks here only give fast feedback; the server checks the same rules again,
     * because a client can never be trusted to validate for the server.
     */
    fun submit(email: String, password: String, displayName: String) {
        val current = _state.value
        if (current.isLoading) return  // ignore double taps while a request is running

        val trimmedEmail = email.trim()
        val trimmedName = displayName.trim()

        val emailError = when {
            trimmedEmail.isEmpty() -> R.string.auth_error_email_required
            // Same simple rule as the backend: '@' with something on both sides.
            trimmedEmail.indexOf('@').let { at -> at <= 0 || at == trimmedEmail.lastIndex } ->
                R.string.auth_error_email_invalid
            else -> null
        }
        val passwordError = when {
            password.isEmpty() -> R.string.auth_error_password_required
            // Checked in both modes: every account was registered with this rule, so a
            // shorter password can never be right and needs no round trip to the server.
            password.length < MIN_PASSWORD_LENGTH -> R.string.auth_error_password_short
            else -> null
        }
        val displayNameError = when {
            current.isLoginMode -> null
            trimmedName.isEmpty() -> R.string.auth_error_display_name_required
            trimmedName.length > MAX_DISPLAY_NAME_LENGTH -> R.string.auth_error_display_name_long
            else -> null
        }

        if (emailError != null || passwordError != null || displayNameError != null) {
            _state.update {
                it.copy(
                    emailError = emailError,
                    passwordError = passwordError,
                    displayNameError = displayNameError,
                    formError = null,
                )
            }
            return
        }

        _state.update { it.copy(isLoading = true, formError = null) }
        // viewModelScope is cancelled when the ViewModel is cleared (the screen is left for
        // good), so a late answer never updates a screen that no longer exists.
        viewModelScope.launch {
            val result = if (current.isLoginMode) {
                repository.login(trimmedEmail, password)
            } else {
                repository.register(trimmedEmail, password, trimmedName)
            }
            _state.update {
                when (result) {
                    is AuthResult.Success -> it.copy(isLoading = false, isSignedIn = true)
                    is AuthResult.Failure -> it.copy(isLoading = false, formError = result.messageRes)
                }
            }
        }
    }
}
