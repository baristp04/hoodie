package com.hoodie.plugins

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respondText

/**
 * StatusPages eklentisi: rotalarda fırlatılan yakalanmamış istisnaları
 * anlamlı HTTP yanıtlarına çevirir.
 */
fun Application.configureStatusPages() {
    install(StatusPages) {
        // TODO: Uygulamaya özel istisnalar için eşlemeler ekle, örn.
        //  exception<IllegalArgumentException> -> 400 Bad Request,
        //  exception<NotFoundException> -> 404 Not Found.

        // Son çare: beklenmeyen her hata loglanır ve 500 döner.
        exception<Throwable> { call, cause ->
            call.application.log.error("Beklenmeyen hata", cause)
            call.respondText("Sunucu hatası", status = HttpStatusCode.InternalServerError)
        }
    }
}
