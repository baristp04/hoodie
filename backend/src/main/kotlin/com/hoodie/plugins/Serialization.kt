package com.hoodie.plugins

import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import kotlinx.serialization.json.Json

/**
 * Installs the ContentNegotiation plugin with kotlinx.serialization JSON.
 *
 * Routes can then read a JSON body with `call.receive<Dto>()` and
 * return an object as JSON with `call.respond(dto)`.
 */
fun Application.configureSerialization() {
    install(ContentNegotiation) {
        json(
            Json {
                // Ignore extra fields sent by the client instead of failing.
                ignoreUnknownKeys = true
                // Indented output, easier to read during development.
                prettyPrint = true
            },
        )
    }
}
