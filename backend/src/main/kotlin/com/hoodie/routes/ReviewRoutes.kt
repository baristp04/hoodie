package com.hoodie.routes

import com.hoodie.db.Places
import com.hoodie.db.Reviews
import com.hoodie.db.Users
import com.hoodie.models.CreateReviewRequest
import com.hoodie.plugins.ApiException
import com.hoodie.plugins.JWT_AUTH
import com.hoodie.plugins.dbQuery
import com.hoodie.plugins.userId
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import org.jetbrains.exposed.v1.core.CustomFunction
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.stringLiteral
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.JavaInstantColumnType
import org.jetbrains.exposed.v1.jdbc.insertAndGetId
import org.jetbrains.exposed.v1.jdbc.select

private const val MAX_COMMENT_LENGTH = 1000

// Current time as a UTC wall-clock value, matching how places and photos store created_at.
private val reviewUtcNow = CustomFunction("timezone", JavaInstantColumnType(), stringLiteral("UTC"), CurrentTimestamp)

/** Review routes (see docs/API.md, section "Reviews"). Owner: Person C. */
fun Route.reviewRoutes() {
    authenticate(JWT_AUTH) {
        // Adds a review. The author comes from the token. The same user may review a place
        // more than once (the contract allows it), so there is no uniqueness check.
        post("/places/{id}/reviews") {
            val placeId = call.parameters["id"]?.toLongOrNull()
                ?: throw ApiException(HttpStatusCode.BadRequest, "Invalid place ID")
            val userId = call.userId()
            val request = call.receive<CreateReviewRequest>()

            // Validate before touching the database.
            if (request.rating !in 1..5) {
                throw ApiException(HttpStatusCode.BadRequest, "Rating must be between 1 and 5")
            }
            val comment = request.comment
            if (comment != null && (comment.codePointCount(0, comment.length) > MAX_COMMENT_LENGTH || '\u0000' in comment)) {
                throw ApiException(HttpStatusCode.BadRequest, "Comment must be at most $MAX_COMMENT_LENGTH valid characters")
            }

            val created = dbQuery {
                if (Places.select(Places.id).where { Places.id eq placeId }.empty()) {
                    throw ApiException(HttpStatusCode.NotFound, "Place not found")
                }
                // A token can outlive its user; do not let the insert fail on the foreign key.
                if (Users.select(Users.id).where { Users.id eq userId }.empty()) {
                    throw ApiException(HttpStatusCode.Unauthorized, "Invalid or expired token")
                }
                val id = Reviews.insertAndGetId {
                    it[Reviews.placeId] = placeId
                    it[Reviews.userId] = userId
                    it[rating] = request.rating
                    it[Reviews.comment] = comment
                    it[createdAt] = reviewUtcNow
                }.value
                loadReview(id)
            }
            call.respond(HttpStatusCode.Created, created)
        }
    }
}
