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
 * Sunucunun giriş noktası.
 *
 * Netty motoruyla gömülü (embedded) bir Ktor sunucusu başlatır.
 * - host "0.0.0.0": tüm ağ arayüzlerini dinler; Android emülatörü
 *   bilgisayara 10.0.2.2 adresiyle ulaştığı için gereklidir.
 * - port 8080: Android tarafındaki API_BASE_URL ile aynı olmalıdır.
 * - wait = true: ana iş parçacığı sunucu kapanana kadar bekler.
 */
fun main() {
    embeddedServer(Netty, port = 8080, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

/**
 * Uygulama modülü: tüm Ktor eklentilerini (plugin) sırayla kurar.
 *
 * Sıra önemlidir:
 * 1. Serileştirme  – JSON gövdeleri okuyup yazabilmek için.
 * 2. Güvenlik      – JWT doğrulayıcısı, rotalardan önce tanımlanmalı.
 * 3. StatusPages   – hataları uygun HTTP koduna çevirir.
 * 4. Veritabanı    – bağlantı havuzu; ortam değişkeni eksikse burada durur.
 * 5. Rotalar       – en son, çünkü yukarıdakilere bağımlıdır.
 */
fun Application.module() {
    configureSerialization()
    configureSecurity()
    configureStatusPages()
    configureDatabase()
    configureRouting()
}
