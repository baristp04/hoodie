package com.hoodie.db

import org.jetbrains.exposed.v1.core.CustomFunction
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.stringLiteral
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.JavaInstantColumnType
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import org.mindrot.jbcrypt.BCrypt
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId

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
// Later additions use ids from 1001: the shared database already holds places that users added
// after the first six, so 7, 8, ... are taken there.
//
// Two things are updated on rows that exist: sample places from before the opening hours were
// introduced get theirs, and sample events that are over move to new dates, so the demo always
// has upcoming events.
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
    val opensAt: String? = null,
    val closesAt: String? = null,
    val event: SeedEvent? = null,
)

/** Dates of a sample event, counted from the day the server starts (Turkish time). */
private data class SeedEvent(val startDay: Long, val startTime: String, val endDay: Long, val endTime: String) {
    val startsAt: OffsetDateTime get() = timeOf(startDay, startTime)
    val endsAt: OffsetDateTime get() = timeOf(endDay, endTime)

    private fun timeOf(day: Long, time: String): OffsetDateTime =
        LocalDate.now(ISTANBUL).plusDays(day).atTime(LocalTime.parse(time)).atZone(ISTANBUL).toOffsetDateTime()
}

private val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")

private data class SeedReview(val id: Long, val placeId: Long, val authorEmail: String, val rating: Int, val comment: String?)

private val seedUsers = listOf(
    SeedUser("test@hoodie.dev", "Test User"),
    SeedUser("ayse@hoodie.dev", "Ayşe"),
)

// Approximate real coordinates around Kadıköy / Karaköy, Istanbul, so that a nearby search
// from the same area returns several places. Every category in docs/API.md has at least one.
// Cafe, restaurant and workspace names, the opening hours and the events are made up.
private val seedPlaces = listOf(
    SeedPlace(1, "Moda Kahve", "Deniz manzaralı küçük bir kahveci.", "cafe", 40.9862, 29.0253, "Moda Cd., Kadıköy", "test@hoodie.dev", "08:00", "23:00"),
    SeedPlace(2, "Yoğurtçu Parkı", "Kadıköy'ün ortasında geniş bir park.", "park", 40.9836, 29.0349, "Caferağa, Kadıköy", "test@hoodie.dev", "00:00", "00:00"),
    SeedPlace(3, "Sahil Lokantası", null, "restaurant", 40.9915, 29.0230, null, "ayse@hoodie.dev", "11:00", "01:00"),
    SeedPlace(4, "İstanbul Modern", "Modern ve çağdaş sanat müzesi.", "museum", 41.0266, 28.9836, "Kılıçali Paşa, Beyoğlu", "ayse@hoodie.dev", "10:00", "18:00"),
    SeedPlace(5, "Marmara Üniversitesi Göztepe Kampüsü", null, "school", 40.9877, 29.0540, "Göztepe, Kadıköy", "test@hoodie.dev", "08:00", "21:00"),
    SeedPlace(6, "Haydarpaşa Garı", "Tarihi tren garı.", "other", 40.9969, 29.0190, "Rasimpaşa, Kadıköy", "ayse@hoodie.dev"),
    SeedPlace(1001, "Rıhtım Ortak Ofis", "Hızlı internet, sessiz çalışma salonu ve toplantı odaları.", "workspace", 40.9932, 29.0247, "Rıhtım Cd., Kadıköy", "test@hoodie.dev", "08:00", "22:00"),
    SeedPlace(1002, "Yeldeğirmeni Çalışma Evi", "Günün her saati açık ortak çalışma alanı.", "workspace", 40.9952, 29.0298, "Rasimpaşa, Kadıköy", "ayse@hoodie.dev", "00:00", "00:00"),
    SeedPlace(1003, "Moda Sahil Konseri", "Açık havada ücretsiz akustik konser.", "concert", 40.9812, 29.0262, "Moda Sahili, Kadıköy", "test@hoodie.dev", event = SeedEvent(5, "19:00", 5, "22:00")),
    SeedPlace(1004, "Bahariye Caz Gecesi", "Yerel caz topluluklarından canlı performans.", "concert", 40.9885, 29.0290, "Bahariye Cd., Kadıköy", "ayse@hoodie.dev", event = SeedEvent(12, "20:30", 12, "23:30")),
    SeedPlace(1005, "Eski Kadıköy Fotoğraf Sergisi", "Semtin son yüz yılından fotoğraflar.", "exhibition", 40.9899, 29.0262, "Caferağa, Kadıköy", "ayse@hoodie.dev", event = SeedEvent(-7, "10:00", 30, "19:00")),
    SeedPlace(1006, "Karaköy Dijital Sanat Sergisi", "Işık ve sesle kurulan etkileşimli eserler.", "exhibition", 41.0236, 28.9779, "Kemankeş, Karaköy", "test@hoodie.dev", event = SeedEvent(3, "11:00", 60, "20:00")),
)

// Place 1 gets two reviews (so its average is not a whole number) and place 2 gets a review
// without a comment, which covers the nullable "comment" field in docs/API.md.
private val seedReviews = listOf(
    SeedReview(1, 1, "ayse@hoodie.dev", 5, "Kahvesi çok iyi."),
    SeedReview(2, 1, "test@hoodie.dev", 4, "Sakin, ders çalışmak için uygun."),
    SeedReview(3, 2, "ayse@hoodie.dev", 5, null),
    SeedReview(4, 3, "test@hoodie.dev", 3, "Porsiyonlar küçük."),
    SeedReview(5, 4, "ayse@hoodie.dev", 5, "Mutlaka görülmeli."),
    SeedReview(1001, 1001, "ayse@hoodie.dev", 4, "İnternet hızlı, öğleden sonra kalabalık."),
    SeedReview(1002, 1002, "test@hoodie.dev", 5, "Gece çalışmak için birebir."),
    SeedReview(1003, 1005, "test@hoodie.dev", 5, "Eski iskele fotoğrafları çok etkileyici."),
)

/** The test user's favorites, as (user e-mail, place id). */
private val seedFavorites = listOf(
    "test@hoodie.dev" to 1L,
    "test@hoodie.dev" to 4L,
    "test@hoodie.dev" to 1004L,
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
            it[opensAt] = place.opensAt
            it[closesAt] = place.closesAt
            it[startsAt] = place.event?.startsAt
            it[endsAt] = place.event?.endsAt
        }.insertedCount
        refreshSeedPlace(place)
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

/**
 * Updates an existing sample row (see the top of this file). The name is compared as well, so
 * a place that a user added or renamed is never touched, whatever its id is.
 */
private fun refreshSeedPlace(place: SeedPlace) {
    val isSample = (Places.id eq place.id) and (Places.name eq place.name)
    if (place.opensAt != null) {
        Places.update({ isSample and Places.opensAt.isNull() and Places.startsAt.isNull() }) {
            it[opensAt] = place.opensAt
            it[closesAt] = place.closesAt
        }
    }
    if (place.event != null) {
        Places.update({ isSample and (Places.endsAt less OffsetDateTime.now()) }) {
            it[startsAt] = place.event.startsAt
            it[endsAt] = place.event.endsAt
        }
    }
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
