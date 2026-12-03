package com.hoodie.plugins

import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import kotlinx.serialization.json.Json

/**
 * ContentNegotiation eklentisini kotlinx.serialization JSON ile kurar.
 *
 * Böylece rotalarda `call.receive<Dto>()` ile JSON gövdesi okunabilir,
 * `call.respond(dto)` ile de nesne JSON olarak döndürülebilir.
 */
fun Application.configureSerialization() {
    install(ContentNegotiation) {
        json(
            Json {
                // İstemci fazladan alan gönderirse hata verme, yok say.
                ignoreUnknownKeys = true
                // Geliştirme sırasında okunaklı çıktı.
                prettyPrint = true
            },
        )
    }
}
