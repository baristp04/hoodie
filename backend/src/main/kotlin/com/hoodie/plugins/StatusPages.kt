package com.hoodie.plugins

import com.hoodie.models.ErrorResponse
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.plugins.MissingRequestParameterException
import io.ktor.server.plugins.NotFoundException
import io.ktor.server.plugins.ParameterConversionException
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
 * Turns errors into the JSON error body of docs/API.md: {"error": "..."}.
 *
 * Two kinds of handlers are installed:
 *  - exception<T> handlers for exceptions thrown while handling a request. StatusPages
 *    picks the handler of the most specific matching type, so the Throwable handler at
 *    the end only catches what the others do not.
 *  - a status handler for responses that carry an error status but no body, such as the
 *    404 Ktor sends when no route matches the path.
 *
 * Installed in Application.module() (Application.kt) before configureRouting(), so it
 * covers every route.
 */
fun Application.configureStatusPages() {
    install(StatusPages) {
        // Errors raised on purpose by our own routes (400, 401, 404, 409 ...).
        exception<ApiException> { call, cause ->
            call.respond(cause.status, ErrorResponse(cause.message))
        }

        // A query or path parameter is missing or has the wrong type, e.g. a route reads
        // call.parameters.getOrFail<Double>("lat"). These messages only contain the
        // parameter's name and type ("Request parameter lat is missing"), so they are safe
        // and useful to return.
        exception<MissingRequestParameterException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(cause.message ?: INVALID_REQUEST))
        }
        exception<ParameterConversionException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(cause.message ?: INVALID_REQUEST))
        }

        // The body could not be turned into the requested class: invalid JSON, a missing
        // required field, a wrong type, or a missing/unsupported Content-Type.
        // call.receive<T>() reports this as BadRequestException (wrapping the serializer's
        // error) or ContentTransformationException. The original message is neither logged
        // nor returned, because kotlinx.serialization includes a piece of the received JSON
        // in it, and that JSON may contain a password.
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(INVALID_BODY))
        }
        exception<ContentTransformationException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(INVALID_BODY))
        }

        // Ktor's own "not found" exception, in case a route throws it instead of ApiException.
        exception<NotFoundException> { call, _ ->
            call.respond(HttpStatusCode.NotFound, ErrorResponse(NOT_FOUND))
        }

        // Last resort: any unexpected error is logged with its stack trace for the developers
        // and answered with a generic 500. The exception's message and stack trace stay in the
        // server log; the client never sees internal details such as SQL or class names.
        exception<Throwable> { call, cause ->
            call.application.log.error("Unexpected error on ${call.request.httpMethod.value} ${call.request.path()}", cause)
            call.respond(HttpStatusCode.InternalServerError, ErrorResponse(INTERNAL_ERROR))
        }

        // Error statuses that would otherwise go out with an empty body:
        //  - 404 when no route matches the path (e.g. GET /nope),
        //  - 405 when the path exists but not for this method (e.g. GET /auth/login).
        // A status handler also runs for responses that already have a body, such as
        // ApiException(NotFound, "Place not found") above. Only body-less responses
        // (OutgoingContent.NoContent) are replaced, so those specific messages are kept.
        // With a one-parameter lambda Ktor picks the overload whose receiver gives access
        // to both `call` and `content` (the response that was about to be sent).
        status(HttpStatusCode.NotFound, HttpStatusCode.MethodNotAllowed) { code ->
            if (content is OutgoingContent.NoContent) {
                val message = if (code == HttpStatusCode.NotFound) NOT_FOUND else METHOD_NOT_ALLOWED
                call.respond(code, ErrorResponse(message))
            }
        }
    }
}

private const val INVALID_BODY = "Request body is not valid JSON or a required field is missing"
private const val INVALID_REQUEST = "Invalid request parameter"
private const val NOT_FOUND = "Not found"
private const val METHOD_NOT_ALLOWED = "Method not allowed"
private const val INTERNAL_ERROR = "Internal server error"
