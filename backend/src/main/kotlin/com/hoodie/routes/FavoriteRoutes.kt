package com.hoodie.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route

/** Favori rotaları (bkz. docs/API.md). Hepsi JWT gerektirir. */
fun Route.favoriteRoutes() {
    // TODO: Bu bloğun tamamı authenticate(JWT_AUTH) { } içine alınacak.
    route("/favorites") {
        // TODO: GET /favorites — giriş yapan kullanıcının favori mekanları.
        get {
            call.respond(HttpStatusCode.NotImplemented)
        }

        // TODO: POST /favorites — gövdedeki placeId'yi favorilere ekle.
        post {
            call.respond(HttpStatusCode.NotImplemented)
        }

        // TODO: DELETE /favorites — mekanı favorilerden çıkar
        //  (placeId'nin nasıl alınacağı docs/API.md'de netleştirilecek).
        delete {
            call.respond(HttpStatusCode.NotImplemented)
        }
    }
}
