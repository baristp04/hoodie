package com.hoodie.models

// Request/response models for the authentication endpoints.
// Owner: Person A. Contract: docs/API.md, section "Kimlik doğrulama".
//
// The Android app defines its own copies of these classes in
// android/.../data/remote/dto/AuthDto.kt, so every field name here must match
// the JSON field names in docs/API.md exactly (camelCase).
//
// TODO (Phase 1): write these as @Serializable data classes:
//   RegisterRequest(email: String, password: String, displayName: String)
//       Body of POST /auth/register.
//   LoginRequest(email: String, password: String)
//       Body of POST /auth/login.
//   UserDto(id: Long, email: String, displayName: String)
//       The signed-in user. Never put the password hash in it.
//   AuthResponse(token: String, user: UserDto)
//       Returned by both register (201) and login (200).
