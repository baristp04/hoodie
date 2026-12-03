package com.hoodie.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route

/** Mekan rotaları (bkz. docs/API.md). */
fun Route.placeRoutes() {
    route("/places") {
        // TODO: GET /places?lat&lon&radius&category&q
        //  Sorgu parametrelerini oku, verilen konuma radius (metre) içindeki mekanları
        //  mesafeye göre sırala; category ve q (metin araması) varsa filtrele.
        get {
            call.respond(HttpStatusCode.NotImplemented)
        }

        // TODO: GET /places/{id}
        //  Mekan ayrıntısı: fotoğraflar, ortalama puan ve yorumlarla birlikte.
        get("/{id}") {
            call.respond(HttpStatusCode.NotImplemented)
        }

        // TODO: POST /places  (JWT gerekli -> authenticate(JWT_AUTH) { } içine alınacak)
        //  Yeni mekan ekle; ekleyen kullanıcı token'dan alınır.
        post {
            call.respond(HttpStatusCode.NotImplemented)
        }

        // TODO: POST /places/{id}/photos  (JWT gerekli)
        //  Multipart dosyayı uploads/ klasörüne kaydet, photos tablosuna yolunu yaz.
        post("/{id}/photos") {
            call.respond(HttpStatusCode.NotImplemented)
        }
    }
}
