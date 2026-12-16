package com.hoodie.plugins

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.server.application.Application
import io.ktor.server.application.log
import io.ktor.server.auth.authentication
import io.ktor.server.auth.jwt.jwt
import java.security.SecureRandom
import java.util.Base64

/** Name used on protected routes: `authenticate(JWT_AUTH) { ... }`. */
const val JWT_AUTH = "auth-jwt"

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
 *
 * The token helper for login/register (TODO below) must sign with this same value.
 */
internal val jwtSecret: String =
    System.getenv("JWT_SECRET")?.takeIf { it.isNotBlank() }
        ?: ByteArray(64).also { SecureRandom().nextBytes(it) }.let { Base64.getEncoder().encodeToString(it) }

/** Sets up JWT-based authentication for the routes wrapped in `authenticate(JWT_AUTH)`. */
fun Application.configureSecurity() {
    if (usingRandomSecret) {
        // Only says that a random secret is used; the secret itself is never logged.
        log.info("JWT_SECRET is not set: using a random secret, so users must log in again after a restart.")
    }

    authentication {
        jwt(JWT_AUTH) {
            // Verifies incoming tokens with the same secret and the HMAC256 algorithm.
            verifier(
                JWT.require(Algorithm.HMAC256(jwtSecret))
                    // TODO: add withIssuer(...) / withAudience(...) (must match token creation).
                    .build(),
            )
            validate { credential ->
                // TODO: check the "userId" claim inside the token; if it is valid, return
                //  JWTPrincipal(credential.payload). Until then every token is rejected.
                null
            }
        }
    }

    // TODO: write a helper that creates tokens after login/register (valid for 7 days, see docs/API.md):
    //  JWT.create().withClaim("userId", id).withExpiresAt(...).sign(Algorithm.HMAC256(jwtSecret))
}
