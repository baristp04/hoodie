package com.hoodie

import com.hoodie.plugins.configureDatabase
import com.hoodie.plugins.configureRouting
import com.hoodie.plugins.configureSecurity
import com.hoodie.plugins.configureSerialization
import com.hoodie.plugins.configureStatusPages
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty

/**
 * Entry point of the server.
 *
 * Starts an embedded Ktor server on the Netty engine.
 * - host "0.0.0.0": listens on every network interface, so the Android emulator (which
 *   uses 10.0.2.2 for the computer) and devices on the same network can reach it.
 * - port 8080: must match API_BASE_URL in the Android app.
 * - wait = true: the main thread waits until the server stops.
 */
fun main() {
    embeddedServer(Netty, port = 8080, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

/**
 * Application module: installs every Ktor plugin in order.
 *
 * The order matters:
 * 1. Serialization: reads and writes JSON bodies.
 * 2. Security: the JWT verifier; must be defined before the routes that use it.
 * 3. StatusPages: turns errors into a suitable HTTP status code and a JSON body.
 * 4. Database: connection pool, tables and sample data; the server stops here if
 *    DATABASE_URL is missing.
 * 5. Routing: last, because the routes depend on everything above.
 */
fun Application.module() {
    configureSerialization()
    configureSecurity()
    configureStatusPages()
    configureDatabase()
    configureRouting()
}
