package com.hoodie.plugins

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.server.application.Application
import io.ktor.server.auth.authentication
import io.ktor.server.auth.jwt.jwt

/** Korumalı rotalarda `authenticate(JWT_AUTH) { ... }` ile kullanılacak ad. */
const val JWT_AUTH = "auth-jwt"

/**
 * JWT tabanlı kimlik doğrulamayı kurar.
 *
 * Gizli anahtar (secret) koda gömülmez; JWT_SECRET ortam değişkeninden
 * okunur (devenv, kökteki .env dosyasını otomatik yükler).
 */
fun Application.configureSecurity() {
    val secret = System.getenv("JWT_SECRET")
        ?: error("JWT_SECRET ortam değişkeni tanımlı değil. .env dosyasına JWT_SECRET=... ekleyin.")

    authentication {
        jwt(JWT_AUTH) {
            // Gelen token'ı aynı gizli anahtar ve HMAC256 algoritmasıyla doğrular.
            verifier(
                JWT.require(Algorithm.HMAC256(secret))
                    // TODO: withIssuer(...) / withAudience(...) eklenecek (token üretimiyle aynı olmalı).
                    .build(),
            )
            validate { credential ->
                // TODO: Token içindeki "userId" claim'ini kontrol et; geçerliyse
                //  JWTPrincipal(credential.payload) döndür. Şimdilik tüm token'lar reddedilir.
                null
            }
        }
    }

    // TODO: Token üretimi (login/register sonrası) için yardımcı bir fonksiyon yazılacak:
    //  JWT.create().withClaim("userId", id).withExpiresAt(...).sign(Algorithm.HMAC256(secret))
}
