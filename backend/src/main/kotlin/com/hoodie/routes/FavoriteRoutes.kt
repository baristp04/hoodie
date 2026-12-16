package com.hoodie.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route

/**
 * Favorite routes (see docs/API.md, section "Favoriler"). All of them need a JWT.
 * Owner: Person C.
 */
fun Route.favoriteRoutes() {
    // TODO: wrap this whole block in authenticate(JWT_AUTH) { } once Security.kt is ready.
    route("/favorites") {
        // TODO: GET /favorites — the signed-in user's favorite places as List<PlaceDto>,
        //  most recently added first, distanceMeters = null.
        get {
            call.respond(HttpStatusCode.NotImplemented)
        }

        // TODO: POST /favorites — add the placeId from the body; 404 if the place does not exist,
        //  204 even if it is already a favorite (the composite primary key prevents duplicates).
        post {
            call.respond(HttpStatusCode.NotImplemented)
        }

        // TODO: DELETE /favorites/{placeId} — remove the place from favorites;
        //  204 even if it was not a favorite, 400 if placeId is not a number.
        delete("/{placeId}") {
            call.respond(HttpStatusCode.NotImplemented)
        }
    }
}
