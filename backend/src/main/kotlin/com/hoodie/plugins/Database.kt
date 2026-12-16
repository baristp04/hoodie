package com.hoodie.plugins

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.Application
import io.ktor.server.application.log
import org.jetbrains.exposed.v1.jdbc.Database
import java.net.URI
import java.net.URLDecoder

/**
 * Sets up the connection to the Neon PostgreSQL database.
 *
 * Connection details are never hard-coded; they come from environment variables
 * (`./gradlew run` loads them from backend/.env, see build.gradle.kts):
 * - DATABASE_URL      : required. Either the connection string exactly as Neon shows it,
 *                       postgresql://<user>:<password>@<host>/<db>?sslmode=require
 *                       or a JDBC URL, jdbc:postgresql://<host>/<db>?sslmode=require
 * - DATABASE_USER     : optional; overrides the user name inside DATABASE_URL.
 * - DATABASE_PASSWORD : optional; overrides the password inside DATABASE_URL.
 *
 * If something is missing, the server stops with an error that says what to fix.
 */
fun Application.configureDatabase() {
    val settings = parseDatabaseUrl(requireEnv("DATABASE_URL"))

    // Separate variables win over the credentials embedded in the URL.
    val user = optionalEnv("DATABASE_USER") ?: settings.user
        ?: error("No database user: put it in DATABASE_URL (postgresql://user:password@host/db) or set DATABASE_USER in backend/.env.")
    val password = optionalEnv("DATABASE_PASSWORD") ?: settings.password
        ?: error("No database password: put it in DATABASE_URL (postgresql://user:password@host/db) or set DATABASE_PASSWORD in backend/.env.")

    // HikariCP keeps a pool of open connections instead of opening a new one per request.
    val config = HikariConfig().apply {
        jdbcUrl = settings.jdbcUrl
        username = user
        this.password = password
        driverClassName = "org.postgresql.Driver"
        // Neon's free tier limits the number of connections; a small pool is enough.
        maximumPoolSize = 5
    }

    // Exposed uses this connection for every transaction { } block from now on.
    // HikariDataSource opens its first connection here, so a wrong URL or password
    // fails at startup instead of on the first request.
    Database.connect(HikariDataSource(config))
    log.info("Database connection pool is ready.")

    // TODO: create the schema once the tables are final:
    //  transaction { SchemaUtils.create(Users, Places, Photos, Reviews, Favorites) }
    // TODO: insert development sample data (db/Seed.kt).
}

/** JDBC URL plus the credentials found inside DATABASE_URL (null when the URL has none). */
internal data class DatabaseSettings(val jdbcUrl: String, val user: String?, val password: String?)

/**
 * Turns DATABASE_URL into a JDBC URL that the PostgreSQL driver accepts.
 *
 * Neon gives "postgresql://user:password@host/db?params", but the JDBC driver needs
 * "jdbc:postgresql://host/db?params" with the user and password passed separately.
 * This function accepts both forms, strips the credentials out of the URL and returns them,
 * so the team can paste Neon's string into backend/.env as it is.
 */
internal fun parseDatabaseUrl(raw: String): DatabaseSettings {
    val uri = try {
        URI(raw.trim().removePrefix("jdbc:"))
    } catch (e: Exception) {
        error("DATABASE_URL is not a valid URL. Expected postgresql://user:password@host/db?sslmode=require")
    }
    require(uri.scheme == "postgresql" || uri.scheme == "postgres") {
        "DATABASE_URL must start with postgresql:// (or jdbc:postgresql://)."
    }
    require(!uri.host.isNullOrBlank()) { "DATABASE_URL has no host name." }

    // User info is "user:password", percent-encoded when it contains special characters.
    val userInfo = uri.rawUserInfo?.split(":", limit = 2)
    val user = userInfo?.getOrNull(0)?.takeIf { it.isNotEmpty() }?.let(::decode)
    val password = userInfo?.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let(::decode)

    // Rebuild the URL without the user info; keep the port, database path and query (sslmode etc.).
    val port = if (uri.port != -1) ":${uri.port}" else ""
    val query = uri.rawQuery?.let { "?$it" } ?: ""
    val jdbcUrl = "jdbc:postgresql://${uri.host}$port${uri.rawPath.orEmpty()}$query"

    return DatabaseSettings(jdbcUrl, user, password)
}

private fun decode(value: String): String = URLDecoder.decode(value, Charsets.UTF_8)

/** Reads a required environment variable, or stops with a message that says how to fix it. */
private fun requireEnv(name: String): String =
    optionalEnv(name)
        ?: error("Environment variable $name is not set. Add it to backend/.env (see backend/.env.example).")

/** Reads an environment variable; blank values count as missing. */
private fun optionalEnv(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }
