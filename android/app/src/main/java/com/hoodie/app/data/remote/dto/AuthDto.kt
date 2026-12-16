package com.hoodie.app.data.remote.dto

// Network models for the authentication endpoints.
// Owner: Person A. Contract: docs/API.md, section "Kimlik doğrulama".
//
// The backend defines its own copies in backend/.../models/AuthDto.kt. Both sides are
// serialized with kotlinx.serialization, so property names must match the JSON field
// names in docs/API.md exactly (or be mapped with @SerialName).
//
// TODO (Phase 1): write these as @Serializable data classes:
//   RegisterRequest(email: String, password: String, displayName: String)
//   LoginRequest(email: String, password: String)
//   UserDto(id: Long, email: String, displayName: String)
//   AuthResponse(token: String, user: UserDto)
//       The token is handed to TokenStore; never log it.
