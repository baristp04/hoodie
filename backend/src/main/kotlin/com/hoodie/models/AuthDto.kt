package com.hoodie.models

import kotlinx.serialization.Serializable

// Request/response models for the authentication endpoints.
// Owner: Person A. Contract: docs/API.md, section "Authentication".
//
// The Android app defines its own copies of these classes in
// android/.../data/remote/dto/AuthDto.kt, so every property name here must match
// the JSON field names in docs/API.md exactly (camelCase).
//
// None of the request fields have default values: if the JSON body leaves one out,
// kotlinx.serialization fails, Ktor turns that into a BadRequestException and
// StatusPages answers 400 (see plugins/StatusPages.kt). Fields that are present but
// empty are checked in routes/AuthRoutes.kt.
//
// The classes holding a password or a token override toString(). A data class prints all
// of its properties by default, so logging one by mistake (e.g. "got $request") would put
// the secret into the server log; the override prints a mask instead.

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

/** The signed-in user, as returned inside AuthResponse. Never contains the password hash. */
@Serializable
data class UserDto(
    val id: Long,
    val email: String,
    val displayName: String,
)

/** Response of both POST /auth/register (201) and POST /auth/login (200). */
@Serializable
data class AuthResponse(
    val token: String,
    val user: UserDto,
) {
    override fun toString() = "AuthResponse(token=***, user=$user)"
}
