package com.hoodie.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route

/** Kimlik doğrulama rotaları (bkz. docs/API.md). Korumasızdır. */
fun Route.authRoutes() {
    route("/auth") {
        // TODO: POST /auth/register
        //  Gövdeyi oku, e-posta benzersiz mi kontrol et, parolayı BCrypt ile hash'le,
        //  users tablosuna ekle, JWT üret ve döndür.
        post("/register") {
            call.respond(HttpStatusCode.NotImplemented)
        }

        // TODO: POST /auth/login
        //  Kullanıcıyı e-posta ile bul, BCrypt.checkpw ile parolayı doğrula, JWT döndür.
        post("/login") {
            call.respond(HttpStatusCode.NotImplemented)
        }
    }
}
