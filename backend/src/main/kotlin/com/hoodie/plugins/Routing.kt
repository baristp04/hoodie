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
 * Tüm HTTP rotalarını tek yerde toplar.
 * Her özellik kendi dosyasında `fun Route.xxxRoutes()` olarak tanımlıdır.
 */
fun Application.configureRouting() {
    routing {
        // Sağlık kontrolü: sunucunun ayakta olduğunu doğrulamak için.
        get("/health") {
            call.respondText("ok")
        }

        // Yüklenen fotoğraflar /uploads/<dosya> adresinden statik olarak sunulur.
        staticFiles("/uploads", File("uploads"))

        authRoutes()
        placeRoutes()
        reviewRoutes()
        favoriteRoutes()
    }
}
