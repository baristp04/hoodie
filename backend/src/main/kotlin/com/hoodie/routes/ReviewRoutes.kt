package com.hoodie.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post

/** Yorum ve puan rotaları (bkz. docs/API.md). */
fun Route.reviewRoutes() {
    // TODO: POST /places/{id}/reviews  (JWT gerekli -> authenticate(JWT_AUTH) { } içine alınacak)
    //  Gövdeden yorum metni ve 1-5 arası puanı oku, puan aralığını doğrula,
    //  reviews tablosuna ekle.
    post("/places/{id}/reviews") {
        call.respond(HttpStatusCode.NotImplemented)
    }
}
