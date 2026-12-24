package com.hoodie.routes

import com.hoodie.db.Favorites
import com.hoodie.db.Photos
import com.hoodie.db.Places
import com.hoodie.db.Reviews
import com.hoodie.db.Users
import com.hoodie.models.AuthorDto
import com.hoodie.models.PhotoDto
import com.hoodie.models.PlaceDetailDto
import com.hoodie.models.PlaceDto
import com.hoodie.models.ReviewDto
import com.hoodie.models.toApiText
import org.jetbrains.exposed.v1.core.CustomFunction
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.stringLiteral
import org.jetbrains.exposed.v1.javatime.JavaOffsetDateTimeColumnType
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import kotlin.math.roundToInt

// Database reads shared by the detail, review and favorite routes (Person C).
// Every function must be called inside `dbQuery { }`: they only run queries and do not
// open a transaction themselves.

/**
 * The `created_at` columns are `timestamp WITHOUT time zone` holding UTC wall-clock values.
 * `timezone('UTC', column)` tells PostgreSQL to read them as UTC, so the JDBC driver does not
 * apply the JVM's local time zone and the ISO text we return really is UTC.
 */
private fun utcOf(column: org.jetbrains.exposed.v1.core.Column<java.time.Instant>) =
    CustomFunction("timezone", JavaOffsetDateTimeColumnType(), stringLiteral("UTC"), column)

/** Average of the ratings rounded to one decimal place, or null when there are none. */
private fun averageOf(ratings: List<Int>): Double? =
    if (ratings.isEmpty()) null else (ratings.average() * 10).roundToInt() / 10.0

/** Reads the reviews of one place, newest first (id breaks ties). */
internal fun loadReviews(placeId: Long): List<ReviewDto> {
    val createdAtUtc = utcOf(Reviews.createdAt)
    return Reviews.innerJoin(Users)
        .select(Reviews.id, Reviews.rating, Reviews.comment, Users.id, Users.displayName, createdAtUtc)
        .where { Reviews.placeId eq placeId }
        .orderBy(Reviews.createdAt to SortOrder.DESC, Reviews.id to SortOrder.DESC)
        .map { it.toReviewDto(createdAtUtc) }
}

/** Reads one review by id (used to answer POST /places/{id}/reviews). */
internal fun loadReview(reviewId: Long): ReviewDto {
    val createdAtUtc = utcOf(Reviews.createdAt)
    return Reviews.innerJoin(Users)
        .select(Reviews.id, Reviews.rating, Reviews.comment, Users.id, Users.displayName, createdAtUtc)
        .where { Reviews.id eq reviewId }
        .single()
        .toReviewDto(createdAtUtc)
}

private fun ResultRow.toReviewDto(createdAtUtc: CustomFunction<java.time.OffsetDateTime>) = ReviewDto(
    id = this[Reviews.id].value,
    rating = this[Reviews.rating],
    comment = this[Reviews.comment],
    author = AuthorDto(this[Users.id].value, this[Users.displayName]),
    createdAt = this[createdAtUtc].toInstant().toString(),
)

/** Everything GET /places/{id} returns, or null when the place does not exist. */
internal fun loadPlaceDetail(placeId: Long): PlaceDetailDto? {
    val createdAtUtc = utcOf(Places.createdAt)
    val row = Places.innerJoin(Users)
        .select(
            Places.id, Places.name, Places.description, Places.category, Places.latitude,
            Places.longitude, Places.address, Places.opensAt, Places.closesAt, Places.startsAt, Places.endsAt,
            Users.id, Users.displayName, createdAtUtc,
        )
        .where { Places.id eq placeId }
        .singleOrNull() ?: return null

    // Photos keep upload order; the first one is the cover photo.
    val photos = Photos.select(Photos.id, Photos.filePath)
        .where { Photos.placeId eq placeId }
        .orderBy(Photos.createdAt to SortOrder.ASC, Photos.id to SortOrder.ASC)
        .map { PhotoDto(it[Photos.id].value, "/uploads/${it[Photos.filePath]}") }

    val reviews = loadReviews(placeId)
    return PlaceDetailDto(
        id = row[Places.id].value,
        name = row[Places.name],
        description = row[Places.description],
        category = row[Places.category],
        latitude = row[Places.latitude],
        longitude = row[Places.longitude],
        address = row[Places.address],
        createdBy = AuthorDto(row[Users.id].value, row[Users.displayName]),
        createdAt = row[createdAtUtc].toInstant().toString(),
        averageRating = averageOf(reviews.map { it.rating }),
        reviewCount = reviews.size,
        opensAt = row[Places.opensAt],
        closesAt = row[Places.closesAt],
        startsAt = row[Places.startsAt]?.toApiText(),
        endsAt = row[Places.endsAt]?.toApiText(),
        photos = photos,
        reviews = reviews,
    )
}

/** The user's favorite places, most recently added first. */
internal fun loadFavoritePlaces(userId: Long): List<PlaceDto> =
    Favorites.innerJoin(Places)
        .select(Places.columns)
        .where { Favorites.userId eq userId }
        .orderBy(Favorites.createdAt to SortOrder.DESC, Favorites.placeId to SortOrder.DESC)
        .toList()
        .toPlaceDtos()

/** The places and events the user has added, newest first, including events that are over. */
internal fun loadOwnPlaces(userId: Long): List<PlaceDto> =
    Places.selectAll()
        .where { Places.createdBy eq userId }
        .orderBy(Places.createdAt to SortOrder.DESC, Places.id to SortOrder.DESC)
        .toList()
        .toPlaceDtos()

/** No search location exists for these lists, so distanceMeters is always null. */
private fun List<ResultRow>.toPlaceDtos(): List<PlaceDto> {
    if (isEmpty()) return emptyList()

    // Load ratings and cover photos for all places at once instead of one query per place.
    val ids = map { it[Places.id] }
    val ratingsByPlace = Reviews.select(Reviews.placeId, Reviews.rating)
        .where { Reviews.placeId inList ids }
        .groupBy({ it[Reviews.placeId] }, { it[Reviews.rating] })
    val covers = Photos.select(Photos.placeId, Photos.filePath)
        .where { Photos.placeId inList ids }
        .orderBy(Photos.createdAt to SortOrder.ASC, Photos.id to SortOrder.ASC)
        .toList()
        .distinctBy { it[Photos.placeId] }
        .associate { it[Photos.placeId] to "/uploads/${it[Photos.filePath]}" }

    return map { row ->
        val ratings = ratingsByPlace[row[Places.id]].orEmpty()
        placeDto(row, averageOf(ratings), ratings.size, covers[row[Places.id]], distanceMeters = null)
    }
}

/** Builds the list model from a row of the places table and the values computed around it. */
internal fun placeDto(
    row: ResultRow,
    averageRating: Double?,
    reviewCount: Int,
    coverPhotoUrl: String?,
    distanceMeters: Int?,
) = PlaceDto(
    id = row[Places.id].value,
    name = row[Places.name],
    category = row[Places.category],
    latitude = row[Places.latitude],
    longitude = row[Places.longitude],
    address = row[Places.address],
    averageRating = averageRating,
    reviewCount = reviewCount,
    coverPhotoUrl = coverPhotoUrl,
    distanceMeters = distanceMeters,
    opensAt = row[Places.opensAt],
    closesAt = row[Places.closesAt],
    startsAt = row[Places.startsAt]?.toApiText(),
    endsAt = row[Places.endsAt]?.toApiText(),
)
