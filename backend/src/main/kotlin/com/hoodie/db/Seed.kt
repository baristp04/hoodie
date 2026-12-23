package com.hoodie.db

import org.jetbrains.exposed.v1.core.CustomFunction
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.stringLiteral
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.JavaInstantColumnType
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.mindrot.jbcrypt.BCrypt

// Sample data for development and the demo.
//
// The seed runs on every server start (see Database.kt) and is idempotent: running it twice
// never creates duplicates. A row that already exists is simply skipped:
//   - users are looked up by their unique e-mail first and inserted only if missing
//     (INSERT ... ON CONFLICT would also skip them, but PostgreSQL still takes a number from
//     the id sequence on every attempt, so user ids would jump by 2 on each restart),
//   - places and reviews use fixed ids and INSERT ... ON CONFLICT DO NOTHING (Exposed's
//     insertIgnore); place 1 always exists, so the detail screen can be tested with placeId = 1,
//   - favorites use insertIgnore on their (user_id, place_id) primary key.
//
// Because places and reviews are inserted with explicit ids, PostgreSQL's id sequences do
// not move forward on their own. resetSequence() moves them past the highest id afterwards,
// otherwise the first place created through the API would also try to get id 1 and fail.
//
// Test accounts (also listed in backend/README.md); these are sample data, not secrets:
//   test@hoodie.dev / test123   (display name "Test User")
//   ayse@hoodie.dev / test123   (display name "Ayşe")

/**
 * Current time as a UTC wall-clock value: timezone('UTC', CURRENT_TIMESTAMP) in SQL.
 *
 * The created_at columns have no time zone, and the API reads them as UTC. Their default,
 * CURRENT_TIMESTAMP, is converted to the time zone of the database session. Through Neon's
 * connection pooler that zone is GMT, so the default is fine there. On a direct connection
 * (e.g. a local PostgreSQL) the JDBC driver sets it to the computer's zone: in Turkey the
 * sample reviews were stored 3 hours ahead and stayed above newer reviews. Writing UTC
 * explicitly, as the place and review routes do, is right in both cases.
 */
private val seedUtcNow = CustomFunction("timezone", JavaInstantColumnType(), stringLiteral("UTC"), CurrentTimestamp)

/** Password of both seed users. Only its BCrypt hash is stored in the database. */
private const val SEED_PASSWORD = "test123"

private data class SeedUser(val email: String, val displayName: String)

private data class SeedPlace(
    val id: Long,
    val name: String,
    val description: String?,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    val createdByEmail: String,
)

private data class SeedReview(val id: Long, val placeId: Long, val authorEmail: String, val rating: Int, val comment: String?)

private val seedUsers = listOf(
    SeedUser("test@hoodie.dev", "Test User"),
    SeedUser("ayse@hoodie.dev", "Ayşe"),
)

// Approximate real coordinates around Kadıköy / Karaköy, Istanbul, so that a nearby search
// from the same area returns several places. One place per category in docs/API.md,
// except "other" which has one too. Cafe and restaurant names are made up.
private val seedPlaces = listOf(
    SeedPlace(1, "Moda Kahve", "Deniz manzaralı küçük bir kahveci.", "cafe", 40.9862, 29.0253, "Moda Cd., Kadıköy", "test@hoodie.dev"),
    SeedPlace(2, "Yoğurtçu Parkı", "Kadıköy'ün ortasında geniş bir park.", "park", 40.9836, 29.0349, "Caferağa, Kadıköy", "test@hoodie.dev"),
    SeedPlace(3, "Sahil Lokantası", null, "restaurant", 40.9915, 29.0230, null, "ayse@hoodie.dev"),
    SeedPlace(4, "İstanbul Modern", "Modern ve çağdaş sanat müzesi.", "museum", 41.0266, 28.9836, "Kılıçali Paşa, Beyoğlu", "ayse@hoodie.dev"),
    SeedPlace(5, "Marmara Üniversitesi Göztepe Kampüsü", null, "school", 40.9877, 29.0540, "Göztepe, Kadıköy", "test@hoodie.dev"),
    SeedPlace(6, "Haydarpaşa Garı", "Tarihi tren garı.", "other", 40.9969, 29.0190, "Rasimpaşa, Kadıköy", "ayse@hoodie.dev"),
)

// Place 1 gets two reviews (so its average is not a whole number) and place 2 gets a review
// without a comment, which covers the nullable "comment" field in docs/API.md.
private val seedReviews = listOf(
    SeedReview(1, 1, "ayse@hoodie.dev", 5, "Kahvesi çok iyi."),
    SeedReview(2, 1, "test@hoodie.dev", 4, "Sakin, ders çalışmak için uygun."),
    SeedReview(3, 2, "ayse@hoodie.dev", 5, null),
    SeedReview(4, 3, "test@hoodie.dev", 3, "Porsiyonlar küçük."),
    SeedReview(5, 4, "ayse@hoodie.dev", 5, "Mutlaka görülmeli."),
)

/** The test user's favorites, as (user e-mail, place id). */
private val seedFavorites = listOf(
    "test@hoodie.dev" to 1L,
    "test@hoodie.dev" to 4L,
)

/**
 * Inserts the sample data that is missing and returns how many rows were added
 * (0 when everything was already there). Runs in a single transaction: either all
 * missing rows are added or none.
 */
fun seedDatabase(): Int = transaction {
    var inserted = 0

    // Users first, because places, reviews and favorites point to them. An existing user is
    // left as it is (its password is never reset), and the slow BCrypt hash is only computed
    // for users that are actually inserted.
    for (user in seedUsers) {
        val exists = !Users.selectAll().where { Users.email eq user.email }.empty()
        if (!exists) {
            Users.insert {
                it[email] = user.email
                it[passwordHash] = BCrypt.hashpw(SEED_PASSWORD, BCrypt.gensalt())
                it[displayName] = user.displayName
            }
            inserted++
        }
    }
    // Map each seed e-mail to the id the database actually gave it.
    val userIds = seedUsers.associate { it.email to userIdByEmail(it.email) }

    for (place in seedPlaces) {
        inserted += Places.insertIgnore {
            it[id] = place.id
            it[name] = place.name
            it[description] = place.description
            it[category] = place.category
            it[latitude] = place.latitude
            it[longitude] = place.longitude
            it[address] = place.address
            it[createdBy] = userIds.getValue(place.createdByEmail)
            it[createdAt] = seedUtcNow
        }.insertedCount
    }

    for (review in seedReviews) {
        inserted += Reviews.insertIgnore {
            it[id] = review.id
            it[placeId] = review.placeId
            it[userId] = userIds.getValue(review.authorEmail)
            it[rating] = review.rating
            it[comment] = review.comment
            it[createdAt] = seedUtcNow
        }.insertedCount
    }

    for ((email, placeId) in seedFavorites) {
        inserted += Favorites.insertIgnore {
            it[userId] = userIds.getValue(email)
            it[Favorites.placeId] = placeId
        }.insertedCount
    }

    // Explicit ids were used above, so move the id sequences past the highest id.
    resetSequence("places")
    resetSequence("reviews")

    inserted
}

/** Looks up a user's id by e-mail; the user is known to exist at this point. */
private fun userIdByEmail(email: String): Long =
    Users.selectAll().where { Users.email eq email }.single()[Users.id].value

/**
 * Sets the table's id sequence to the current highest id, so the next nextval() returns
 * MAX(id) + 1. Table names are fixed strings from this file, never user input.
 */
private fun JdbcTransaction.resetSequence(table: String) {
    exec("SELECT setval(pg_get_serial_sequence('$table', 'id'), (SELECT COALESCE(MAX(id), 1) FROM $table))")
}
