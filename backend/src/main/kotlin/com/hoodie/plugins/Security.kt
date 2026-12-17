package com.hoodie.plugins

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.hoodie.models.ErrorResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.log
import io.ktor.server.auth.authentication
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.Base64

/**
 * Name of the JWT authentication provider. Protected routes are wrapped like this:
 *
 *     authenticate(JWT_AUTH) {
 *         post("/favorites") {
 *             val userId = call.userId()   // id of the signed-in user, taken from the token
 *             ...
 *         }
 *     }
 *
 * A request without a valid token never reaches the route: the provider answers
 * 401 with {"error": "..."} itself (see `challenge` below).
 */
const val JWT_AUTH = "auth-jwt"

// Fixed token fields. They are not secrets: they only make sure that a token signed for this
// app is not accepted by another app that happens to use the same secret, and vice versa.
private const val JWT_ISSUER = "hoodie-backend"
private const val JWT_AUDIENCE = "hoodie-app"

/** Name of the claim that carries the user's id (users.id) inside the token. */
private const val USER_ID_CLAIM = "userId"

/** How long a token stays valid (docs/API.md: 7 days). There are no refresh tokens. */
private val TOKEN_LIFETIME: Duration = Duration.ofDays(7)

/** True when JWT_SECRET was not set and a random secret is used for this run. */
private val usingRandomSecret: Boolean = System.getenv("JWT_SECRET").isNullOrBlank()

/**
 * Secret used to sign and verify login tokens.
 *
 * It is never hard-coded. If the JWT_SECRET environment variable is set (for example in
 * backend/.env), that value is used. Otherwise the server creates a random 64-byte secret
 * each time it starts. This keeps local development free of setup, with one side effect:
 * tokens issued before a restart no longer verify, so the app gets 401 and the user simply
 * logs in again (docs/API.md describes this behavior).
 */
internal val jwtSecret: String =
    System.getenv("JWT_SECRET")?.takeIf { it.isNotBlank() }
        ?: ByteArray(64).also { SecureRandom().nextBytes(it) }.let { Base64.getEncoder().encodeToString(it) }

/** HMAC-SHA256 with the secret above; the same object signs and verifies tokens. */
private val algorithm: Algorithm = Algorithm.HMAC256(jwtSecret)

/**
 * Creates the token returned by POST /auth/register and POST /auth/login.
 *
 * The token holds the user's id in the "userId" claim, who issued it and for whom,
 * when it was issued and when it expires (7 days later). It is signed, not encrypted:
 * anyone can read the id inside, but nobody can change it without the secret.
 * Never log the returned value.
 */
fun createToken(userId: Long): String {
    val now = Instant.now()
    return JWT.create()
        .withIssuer(JWT_ISSUER)
        .withAudience(JWT_AUDIENCE)
        .withClaim(USER_ID_CLAIM, userId)
        .withIssuedAt(now)
        .withExpiresAt(now.plus(TOKEN_LIFETIME))
        .sign(algorithm)
}

/**
 * Id of the signed-in user, read from the verified token.
 *
 * Call it only inside `authenticate(JWT_AUTH) { ... }`: there the token has already been
 * checked, so the claim is always present. Outside such a block there is no principal and
 * this throws, which shows up as a 500 and points to the missing `authenticate`.
 */
fun ApplicationCall.userId(): Long =
    principal<JWTPrincipal>()?.payload?.getClaim(USER_ID_CLAIM)?.asLong()
        ?: error("call.userId() was used on a route that is not inside authenticate(JWT_AUTH)")

/** Installs the JWT authentication provider used by `authenticate(JWT_AUTH)`. */
fun Application.configureSecurity() {
    if (usingRandomSecret) {
        // Only says that a random secret is used; the secret itself is never logged.
        log.info("JWT_SECRET is not set: using a random secret, so users must log in again after a restart.")
    }

    authentication {
        jwt(JWT_AUTH) {
            // The verifier checks the signature, the issuer, the audience and the expiry time.
            // A token that fails any of these checks is rejected before `validate` runs.
            verifier(
                JWT.require(algorithm)
                    .withIssuer(JWT_ISSUER)
                    .withAudience(JWT_AUDIENCE)
                    .build(),
            )

            // Runs only for tokens that passed the verifier. A correctly signed token must
            // still carry a numeric userId; otherwise it is treated as invalid (returning null
            // rejects it). The principal returned here is what call.userId() reads later.
            validate { credential ->
                val userId = credential.payload.getClaim(USER_ID_CLAIM).asLong()
                if (userId != null) JWTPrincipal(credential.payload) else null
            }

            // Runs when the token is missing, malformed, expired or rejected by `validate`.
            // It answers 401 with the error body from docs/API.md. The token itself is never
            // logged or echoed back; the message only says which case it was.
            challenge { _, _ ->
                val message = if (call.request.headers[HttpHeaders.Authorization] == null) {
                    "Missing token"
                } else {
                    "Invalid or expired token"
                }
                call.respond(HttpStatusCode.Unauthorized, ErrorResponse(message))
            }
        }
    }
}
