package com.hoodie.db

import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.between
import org.jetbrains.exposed.v1.core.dao.id.LongIdTable
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction

// Exposed table definitions. Keep in sync with the SQL schema used in Neon
// (same column names, types and constraint/index names).

/** Registered users. Only the BCrypt hash of the password is stored. */
object Users : LongIdTable("users") {
    // Case-sensitive unique: lowercase e-mails before saving or looking them up.
    val email = varchar("email", 255).uniqueIndex("users_email_key")
    val passwordHash = varchar("password_hash", 255)
    val displayName = varchar("display_name", 100)
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
}

/** Places shown on the map (WGS84 coordinates). */
object Places : LongIdTable("places") {
    val name = varchar("name", 200)
    val description = text("description").nullable()
    val category = varchar("category", 50) // one of PLACE_CATEGORIES in PlaceRoutes.kt
    val latitude = double("latitude").check("places_latitude_check") { it.between(-90.0, 90.0) }
    val longitude = double("longitude").check("places_longitude_check") { it.between(-180.0, 180.0) }
    val address = varchar("address", 300).nullable()
    val createdBy = reference("created_by", Users) // no cascade: users with places can't be deleted
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    // Daily opening hours of a place as "HH:mm" in local time; both or neither are set.
    val opensAt = varchar("opens_at", 5).nullable()
    val closesAt = varchar("closes_at", 5).nullable()

    // Start and end of an event (a place in one of the EVENT_CATEGORIES). Unlike created_at
    // these columns have a time zone, so they need no conversion when they are read.
    val startsAt = timestampWithTimeZone("starts_at").nullable()
    val endsAt = timestampWithTimeZone("ends_at").nullable()

    init {
        index("idx_places_lat_lon", false, latitude, longitude) // nearby search
        index("idx_places_category", false, category)          // category filter
    }
}

/** Uploaded place photos; filePath is the file name under uploads/. */
object Photos : LongIdTable("photos") {
    val placeId = reference("place_id", Places, onDelete = ReferenceOption.CASCADE)
    val filePath = varchar("file_path", 255)
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    init {
        index("idx_photos_place_id", false, placeId)
    }
}

/** Reviews with a 1-5 rating. */
object Reviews : LongIdTable("reviews") {
    val placeId = reference("place_id", Places, onDelete = ReferenceOption.CASCADE)
    val userId = reference("user_id", Users, onDelete = ReferenceOption.CASCADE)
    val rating = integer("rating").check("reviews_rating_check") { it.between(1, 5) }
    val comment = text("comment").nullable()
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    init {
        index("idx_reviews_place_id", false, placeId)
    }
}

/** Users' favorite places; the composite key prevents duplicates. */
object Favorites : Table("favorites") {
    val userId = reference("user_id", Users, onDelete = ReferenceOption.CASCADE)
    val placeId = reference("place_id", Places, onDelete = ReferenceOption.CASCADE)
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(userId, placeId)

    init {
        index("idx_favorites_place", false, placeId)
    }
}

/**
 * Adds the columns that were introduced after the first version of the schema to a database
 * that already has the places table (SchemaUtils.create only creates missing tables).
 * All of them are nullable, so existing rows stay valid, and IF NOT EXISTS makes it safe to
 * run on every start.
 */
fun JdbcTransaction.addNewColumns() {
    exec(
        """
        ALTER TABLE places
            ADD COLUMN IF NOT EXISTS opens_at VARCHAR(5) NULL,
            ADD COLUMN IF NOT EXISTS closes_at VARCHAR(5) NULL,
            ADD COLUMN IF NOT EXISTS starts_at TIMESTAMP WITH TIME ZONE NULL,
            ADD COLUMN IF NOT EXISTS ends_at TIMESTAMP WITH TIME ZONE NULL
        """.trimIndent(),
    )
}
