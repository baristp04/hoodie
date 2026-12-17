package com.hoodie.app.data.remote.dto

import kotlinx.serialization.Serializable

// Network models for the authentication endpoints.
// Owner: Person A. Contract: docs/API.md, section "Authentication".
//
// The backend defines its own copies in backend/.../models/AuthDto.kt. Both sides are
// serialized with kotlinx.serialization, so the property names below are exactly the JSON
// field names in docs/API.md (camelCase) and exactly the backend's property names.
//
// The classes holding a password or a token override toString(). A data class prints all
// of its properties by default, so logging one by mistake (e.g. Log.d(TAG, "$response"))
// would put the secret into Logcat; the override prints a mask instead.

/** Body of POST /auth/register. */
@Serializable
data class RegisterRequest(
    val email: String,
    val password: String,
    val displayName: String,
) {
    override fun toString() = "RegisterRequest(email=$email, password=***, displayName=$displayName)"
}

/** Body of POST /auth/login. */
@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
) {
    override fun toString() = "LoginRequest(email=$email, password=***)"
}

/** The signed-in user, as returned inside AuthResponse. */
@Serializable
data class UserDto(
    val id: Long,
    val email: String,
    val displayName: String,
)

/**
 * Response of both POST /auth/register (201) and POST /auth/login (200).
 * AuthRepository hands [token] to TokenStore; it is never logged.
 */
@Serializable
data class AuthResponse(
    val token: String,
    val user: UserDto,
) {
    override fun toString() = "AuthResponse(token=***, user=$user)"
}
