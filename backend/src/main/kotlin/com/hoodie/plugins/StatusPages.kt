package com.hoodie.plugins

import com.hoodie.models.ErrorResponse
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.respond

/**
 * An error that should reach the client as `status` with {"error": message}.
 *
 * Routes throw it instead of building the response by hand, which keeps the happy path
 * readable and every error body in the same shape (docs/API.md, "Errors"):
 *
 *     val place = dbQuery { ... } ?: throw ApiException(HttpStatusCode.NotFound, "Place not found")
 *
 * The message is sent to the client, so it must never contain a password, a token or
 * other private data.
 */
class ApiException(val status: HttpStatusCode, override val message: String) : RuntimeException(message)

/**
 * Turns exceptions thrown in route handlers into JSON error responses.
 *
 * StatusPages picks the handler of the most specific matching exception type, so the
 * Throwable handler at the end only catches what the others do not.
 */
fun Application.configureStatusPages() {
    install(StatusPages) {
        // Errors raised on purpose by our own routes (400, 401, 404, 409 ...).
        exception<ApiException> { call, cause ->
            call.respond(cause.status, ErrorResponse(cause.message))
        }

        // The body could not be turned into the requested class: invalid JSON, a missing
        // required field, a wrong type, or a missing/unsupported Content-Type.
        // The original message is neither logged nor returned, because kotlinx.serialization
        // includes a piece of the received JSON in it, and that JSON may contain a password.
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(INVALID_BODY))
        }
        exception<ContentTransformationException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(INVALID_BODY))
        }

        // Last resort: any unexpected error is logged with its stack trace for the developers
        // and answered with a generic 500, without internal details.
        exception<Throwable> { call, cause ->
            call.application.log.error("Unexpected error on ${call.request.httpMethod.value} ${call.request.path()}", cause)
            call.respond(HttpStatusCode.InternalServerError, ErrorResponse("Internal server error"))
        }
    }
}

private const val INVALID_BODY = "Request body is not valid JSON or a required field is missing"
