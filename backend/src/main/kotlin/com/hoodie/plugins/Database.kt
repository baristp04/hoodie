package com.hoodie.plugins

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.Application
import io.ktor.server.application.log
import org.jetbrains.exposed.v1.jdbc.Database

/**
 * Neon PostgreSQL bağlantısını kurar.
 *
 * Bağlantı bilgileri koda gömülmez; şu ortam değişkenlerinden okunur:
 * - DATABASE_URL      : JDBC adresi, örn. jdbc:postgresql://<host>/<db>?sslmode=require
 *                       (Neon'un verdiği "postgresql://..." adresinin başına "jdbc:" eklenir,
 *                       kullanıcı adı/parola URL'den çıkarılıp aşağıdaki değişkenlere yazılır)
 * - DATABASE_USER     : veritabanı kullanıcı adı
 * - DATABASE_PASSWORD : veritabanı parolası
 *
 * Herhangi biri eksikse sunucu anlaşılır bir hata mesajıyla durur.
 */
fun Application.configureDatabase() {
    val url = requireEnv("DATABASE_URL")
    val user = requireEnv("DATABASE_USER")
    val password = requireEnv("DATABASE_PASSWORD")

    // HikariCP: her istekte yeni bağlantı açmak yerine hazır bağlantı havuzu tutar.
    val config = HikariConfig().apply {
        jdbcUrl = url
        username = user
        this.password = password
        driverClassName = "org.postgresql.Driver"
        // Neon ücretsiz katmanında bağlantı sayısı sınırlıdır; küçük bir havuz yeterli.
        maximumPoolSize = 5
    }

    // Exposed, bundan sonraki tüm transaction { } bloklarında bu bağlantıyı kullanır.
    Database.connect(HikariDataSource(config))
    log.info("Veritabanı bağlantı havuzu hazır.")

    // TODO: Tablolar tanımlandıktan sonra şemayı oluştur:
    //  transaction { SchemaUtils.create(Users, Places, Photos, Reviews, Favorites) }
    // TODO: Geliştirme için örnek verileri ekle (db/Seed.kt).
}

/** Ortam değişkenini okur; yoksa ne yapılması gerektiğini söyleyen bir hatayla durur. */
private fun requireEnv(name: String): String =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: error("$name ortam değişkeni tanımlı değil. Kökteki .env dosyasını kontrol edin (bkz. .env.example).")
