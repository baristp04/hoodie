package com.hoodie.routes

import com.hoodie.db.Users
import com.hoodie.models.AuthResponse
import com.hoodie.models.LoginRequest
import com.hoodie.models.RegisterRequest
import com.hoodie.models.UserDto
import com.hoodie.plugins.ApiException
import com.hoodie.plugins.JWT_AUTH
import com.hoodie.plugins.createToken
import com.hoodie.plugins.dbQuery
import com.hoodie.plugins.userId
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.insertAndGetId
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.mindrot.jbcrypt.BCrypt

/** Minimum password length (docs/API.md). */
private const val MIN_PASSWORD_LENGTH = 6

/** Column limits from db/Tables.kt; longer values would make the INSERT fail with a 500. */
private const val MAX_EMAIL_LENGTH = 255
private const val MAX_DISPLAY_NAME_LENGTH = 100

/** PostgreSQL error code for a unique constraint violation (users_email_key). */
private const val UNIQUE_VIOLATION = "23505"

/**
 * Authentication routes (docs/API.md, section "Authentication").
 * Register and login are public: they are how a client gets its token in the first place.
 * GET /auth/me is protected and lets the app check that its stored token still works.
 *
 * Neither the password nor the token is ever logged. Errors are thrown as ApiException
 * and turned into {"error": "..."} by plugins/StatusPages.kt.
 */
fun Route.authRoutes() {
    route("/auth") {
        // POST /auth/register: create a user and sign them in right away.
        post("/register") {
            // A body that is not JSON or lacks a field fails here with 400 (StatusPages).
            val request = call.receive<RegisterRequest>()

            // Normalize before validating, so " Ali@Example.com " is stored and later
            // found as "ali@example.com" (the unique index on users.email is case-sensitive).
            val email = normalizeEmail(request.email)
            val displayName = request.displayName.trim()
            validateEmail(email)
            if (request.password.length < MIN_PASSWORD_LENGTH) {
                throw ApiException(HttpStatusCode.BadRequest, "Password must be at least $MIN_PASSWORD_LENGTH characters")
            }
            if (displayName.isEmpty()) {
                throw ApiException(HttpStatusCode.BadRequest, "Display name is required")
            }
            if (displayName.length > MAX_DISPLAY_NAME_LENGTH) {
                throw ApiException(HttpStatusCode.BadRequest, "Display name must be at most $MAX_DISPLAY_NAME_LENGTH characters")
            }

            // BCrypt is deliberately slow (about 0.1 s) so stolen hashes are hard to crack.
            // It is CPU work, so it runs on Dispatchers.Default instead of a request thread.
            // gensalt() makes a new random salt, so equal passwords get different hashes.
            val passwordHash = withContext(Dispatchers.Default) {
                BCrypt.hashpw(request.password, BCrypt.gensalt())
            }

            val userId = try {
                dbQuery {
                    // Friendly check first; the unique index below still protects against two
                    // requests registering the same e-mail at the same moment.
                    val taken = !Users.selectAll().where { Users.email eq email }.empty()
                    if (taken) {
                        null
                    } else {
                        Users.insertAndGetId {
                            it[Users.email] = email
                            it[Users.passwordHash] = passwordHash
                            it[Users.displayName] = displayName
                        }.value
                    }
                }
            } catch (e: ExposedSQLException) {
                // Lost the race described above: the database rejected the duplicate e-mail.
                if (e.sqlState == UNIQUE_VIOLATION) null else throw e
            } ?: throw ApiException(HttpStatusCode.Conflict, "Email is already registered")

            val user = UserDto(id = userId, email = email, displayName = displayName)
            call.respond(HttpStatusCode.Created, AuthResponse(token = createToken(userId), user = user))
        }

        // POST /auth/login: check the e-mail and password and return a new token.
        post("/login") {
            val request = call.receive<LoginRequest>()
            val email = normalizeEmail(request.email)
            if (email.isEmpty() || request.password.isEmpty()) {
                throw ApiException(HttpStatusCode.BadRequest, "Email and password are required")
            }

            // Load only what is needed to check the password and build the response.
            val row = dbQuery {
                Users.selectAll().where { Users.email eq email }.singleOrNull()?.let {
                    StoredUser(
                        user = UserDto(id = it[Users.id].value, email = it[Users.email], displayName = it[Users.displayName]),
                        passwordHash = it[Users.passwordHash],
                    )
                }
            }

            // checkpw hashes the given password with the salt stored inside the hash and
            // compares the results. The same message is used for an unknown e-mail and a
            // wrong password, so the response does not reveal which e-mails are registered.
            val passwordMatches = row != null && withContext(Dispatchers.Default) {
                BCrypt.checkpw(request.password, row.passwordHash)
            }
            if (row == null || !passwordMatches) {
                throw ApiException(HttpStatusCode.Unauthorized, "Invalid email or password")
            }

            call.respond(HttpStatusCode.OK, AuthResponse(token = createToken(row.user.id), user = row.user))
        }

        // Routes inside this block need a valid token; without one the JWT provider in
        // plugins/Security.kt answers 401 before the handler runs.
        authenticate(JWT_AUTH) {
            // GET /auth/me: the signed-in user. The Android app calls it at startup when a
            // token is stored; a 401 here makes it delete the token and show the login screen.
            get("/me") {
                val userId = call.userId()
                val user = dbQuery {
                    Users.selectAll().where { Users.id eq userId }.singleOrNull()?.let {
                        UserDto(id = it[Users.id].value, email = it[Users.email], displayName = it[Users.displayName])
                    }
                    // The token is signed and still valid, but its user was deleted from the
                    // database (e.g. a developer reset their Neon branch).
                } ?: throw ApiException(HttpStatusCode.NotFound, "User not found")
                call.respond(HttpStatusCode.OK, user)
            }
        }
    }
}

/** A user row together with its password hash; stays inside this file, never sent out. */
private class StoredUser(val user: UserDto, val passwordHash: String)

/** E-mails are compared trimmed and in lowercase, at registration and at login alike. */
private fun normalizeEmail(raw: String): String = raw.trim().lowercase()

/**
 * Simple e-mail check, as agreed for this project: not empty, contains '@' with
 * something on both sides, and fits the column. No confirmation e-mail is sent.
 */
private fun validateEmail(email: String) {
    if (email.isEmpty()) {
        throw ApiException(HttpStatusCode.BadRequest, "Email is required")
    }
    val at = email.indexOf('@')
    if (at <= 0 || at == email.lastIndex) {
        throw ApiException(HttpStatusCode.BadRequest, "Email is not valid")
    }
    if (email.length > MAX_EMAIL_LENGTH) {
        throw ApiException(HttpStatusCode.BadRequest, "Email must be at most $MAX_EMAIL_LENGTH characters")
    }
}
