package com.hoodie.models

import kotlinx.serialization.Serializable

/**
 * Body of every failed response, as defined in docs/API.md ("Errors"):
 *
 *     { "error": "Rating must be between 1 and 5" }
 *
 * `error` is a short English message meant for developers. The Android app does not show it;
 * it chooses its own Turkish text from the HTTP status code.
 *
 * Usage in a route:
 *     call.respond(HttpStatusCode.NotFound, ErrorResponse("Place not found"))
 */
@Serializable
data class ErrorResponse(val error: String)
