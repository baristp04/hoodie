package com.hoodie.routes

import com.hoodie.db.Favorites
import com.hoodie.db.Places
import com.hoodie.models.FavoriteRequest
import com.hoodie.plugins.ApiException
import com.hoodie.plugins.JWT_AUTH
import com.hoodie.plugins.dbQuery
import com.hoodie.plugins.userId
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.select

/**
 * Favorite routes (see docs/API.md, section "Favorites"). All of them need a JWT.
 * Owner: Person C.
 *
 * The user is always taken from the verified token (call.userId()), never from the
 * request, so nobody can read or change another user's favorites.
 */
fun Route.favoriteRoutes() {
    authenticate(JWT_AUTH) {
        route("/favorites") {
            // The signed-in user's favorites as List<PlaceDto>, newest first.
            get {
                val userId = call.userId()
                call.respond(dbQuery { loadFavoritePlaces(userId) })
            }

            // Adds a place. 404 when the place does not exist; 204 even when it is already a
            // favorite. The composite primary key (user_id, place_id) prevents duplicates and
            // INSERT ... ON CONFLICT DO NOTHING keeps a double tap from becoming a 500.
            post {
                val userId = call.userId()
                val request = call.receive<FavoriteRequest>()
                dbQuery {
                    val exists = !Places.select(Places.id).where { Places.id eq request.placeId }.empty()
                    if (!exists) throw ApiException(HttpStatusCode.NotFound, "Place not found")
                    Favorites.insertIgnore {
                        it[Favorites.userId] = userId
                        it[placeId] = request.placeId
                    }
                }
                call.respond(HttpStatusCode.NoContent)
            }

            // Removes a place. 204 even when it was not a favorite (the call is idempotent),
            // 400 when placeId is not a number.
            delete("/{placeId}") {
                val userId = call.userId()
                val placeId = call.parameters["placeId"]?.toLongOrNull()
                    ?: throw ApiException(HttpStatusCode.BadRequest, "Invalid place ID")
                dbQuery {
                    Favorites.deleteWhere { (Favorites.userId eq userId) and (Favorites.placeId eq placeId) }
                }
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
