package com.hoodie.plugins

import com.hoodie.routes.authRoutes
import com.hoodie.routes.favoriteRoutes
import com.hoodie.routes.placeRoutes
import com.hoodie.routes.reviewRoutes
import io.ktor.server.application.Application
import io.ktor.server.http.content.staticFiles
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.io.File

/**
 * Collects every HTTP route in one place.
 * Each feature defines its routes in its own file as `fun Route.xxxRoutes()`.
 *
 * Protected routes are wrapped in `authenticate(JWT_AUTH) { ... }` inside their own
 * feature file (see plugins/Security.kt), not here.
 */
fun Application.configureRouting() {
    routing {
        // Health check: lets you confirm that the server is up (returns plain "ok").
        get("/health") {
            call.respondText("ok")
        }

        // Uploaded photos are served as static files at /uploads/<file>.
        staticFiles("/uploads", File("uploads"))

        authRoutes()      // POST /auth/register, POST /auth/login (public), GET /auth/me (protected)
        placeRoutes()
        reviewRoutes()
        favoriteRoutes()
    }
}
