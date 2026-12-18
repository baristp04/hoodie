package com.hoodie.routes

import com.hoodie.db.Photos
import com.hoodie.db.Places
import com.hoodie.db.Reviews
import com.hoodie.models.PlaceDto
import com.hoodie.plugins.ApiException
import com.hoodie.plugins.dbQuery
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.avg
import org.jetbrains.exposed.v1.core.between
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.andWhere
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val DEFAULT_RADIUS_METERS = 2_000
private const val MAX_RADIUS_METERS = 20_000
private const val MAX_NEARBY_PLACES = 100
private const val EARTH_RADIUS_METERS = 6_371_000.0
private val PLACE_CATEGORIES = setOf("cafe", "restaurant", "park", "museum", "school", "other")

/** Place routes, following docs/API.md, section "Places". */
fun Route.placeRoutes() {
    route("/places") {
        // This public route is also usable without a token. Validate parameters before
        // accessing the database, then return the same PlaceDto used by GET /favorites.
        get {
            val search = parseNearbySearch(call.request.queryParameters)
            call.respond(findNearbyPlaces(search))
        }

        // TODO (Person C): GET /places/{id} returns place details, photos, rating and reviews.
        get("/{id}") {
            call.respond(HttpStatusCode.NotImplemented)
        }

        // TODO (Phase 2): POST /places requires JWT authentication. Use the token's
        // user ID as the creator when inserting a new place.
        post {
            call.respond(HttpStatusCode.NotImplemented)
        }

        // TODO (Phase 2): POST /places/{id}/photos requires JWT authentication.
        // Save the multipart photo under uploads/ and record its file name in Photos.
        post("/{id}/photos") {
            call.respond(HttpStatusCode.NotImplemented)
        }
    }
}

private data class NearbySearch(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val category: String?,
    val query: String?,
)

/** Required coordinates must be finite WGS84 values; malformed filters return JSON 400. */
private fun parseNearbySearch(parameters: Parameters): NearbySearch {
    val latitude = parameters["lat"]?.toDoubleOrNull()
    if (latitude == null || !latitude.isFinite() || latitude !in -90.0..90.0) {
        throw ApiException(HttpStatusCode.BadRequest, "lat must be between -90 and 90")
    }
    val longitude = parameters["lon"]?.toDoubleOrNull()
    if (longitude == null || !longitude.isFinite() || longitude !in -180.0..180.0) {
        throw ApiException(HttpStatusCode.BadRequest, "lon must be between -180 and 180")
    }

    // Only an absent radius uses the default. Explicit invalid or non-positive values
    // are errors; larger valid radii are capped to keep each search bounded.
    val radius = parameters["radius"]?.let { raw ->
        val meters = raw.toLongOrNull()
        if (meters == null || meters <= 0) {
            throw ApiException(HttpStatusCode.BadRequest, "radius must be a positive integer in meters")
        }
        meters.coerceAtMost(MAX_RADIUS_METERS.toLong()).toInt()
    } ?: DEFAULT_RADIUS_METERS

    val category = parameters["category"]
    if (category != null && category !in PLACE_CATEGORIES) {
        throw ApiException(HttpStatusCode.BadRequest, "Unknown category")
    }

    return NearbySearch(latitude, longitude, radius, category, parameters["q"]?.takeIf { it.isNotEmpty() })
}

private data class NearbyPlace(val row: ResultRow, val distanceMeters: Double)

/**
 * Find the actual nearest places in one database transaction. A latitude range reduces
 * the candidate set without excluding places across the antimeridian or near the poles.
 * The exact circular search and text filter run before sorting and limiting the result.
 * Ratings and cover photos are then loaded in batches for the selected places, avoiding
 * a separate database query for each map marker.
 */
private suspend fun findNearbyPlaces(search: NearbySearch): List<PlaceDto> = dbQuery {
    val latitudeDelta = Math.toDegrees(search.radiusMeters / EARTH_RADIUS_METERS)
    val minLatitude = (search.latitude - latitudeDelta).coerceAtLeast(-90.0)
    val maxLatitude = (search.latitude + latitudeDelta).coerceAtMost(90.0)
    val candidates = Places.selectAll().where { Places.latitude.between(minLatitude, maxLatitude) }
    search.category?.let { category -> candidates.andWhere { Places.category eq category } }

    val nearby = candidates.asSequence()
        .filter { row ->
            // Treat q as literal text, including characters such as '%' and '_'.
            val query = search.query
            query == null || row[Places.name].contains(query, ignoreCase = true) ||
                row[Places.description]?.contains(query, ignoreCase = true) == true
        }
        .map { row ->
            NearbyPlace(row, distanceMeters(search, row[Places.latitude], row[Places.longitude]))
        }
        .filter { it.distanceMeters <= search.radiusMeters }
        // Use unrounded distance for the radius check and ordering so whole-meter
        // rounding does not admit outside places or accidentally reverse their order.
        .sortedWith(compareBy<NearbyPlace> { it.distanceMeters }.thenBy { it.row[Places.id].value })
        .take(MAX_NEARBY_PLACES)
        .toList()

    if (nearby.isEmpty()) return@dbQuery emptyList()

    val placeIds = nearby.map { it.row[Places.id] }
    val reviewCount = Reviews.id.count()
    val averageRating = Reviews.rating.avg(scale = 10)
    val ratings = Reviews.select(Reviews.placeId, reviewCount, averageRating)
        .where { Reviews.placeId inList placeIds }
        .groupBy(Reviews.placeId)
        .associateBy { it[Reviews.placeId] }

    // Choose the earliest photo by upload time. ID is a stable tie-breaker when two
    // uploads have identical timestamps. A place without photos has no cover URL.
    val covers = Photos.select(Photos.placeId, Photos.filePath)
        .where { Photos.placeId inList placeIds }
        .orderBy(Photos.createdAt to SortOrder.ASC, Photos.id to SortOrder.ASC)
        .distinctBy { it[Photos.placeId] }
        .associate { it[Photos.placeId] to "/uploads/${it[Photos.filePath]}" }

    nearby.map { place ->
        val row = place.row
        val id = row[Places.id]
        val rating = ratings[id]
        PlaceDto(
            id = id.value,
            name = row[Places.name],
            category = row[Places.category],
            latitude = row[Places.latitude],
            longitude = row[Places.longitude],
            address = row[Places.address],
            averageRating = rating?.get(averageRating)?.toDouble()?.let { (it * 10).roundToInt() / 10.0 },
            reviewCount = rating?.get(reviewCount)?.toInt() ?: 0,
            coverPhotoUrl = covers[id],
            distanceMeters = place.distanceMeters.roundToInt(),
        )
    }
}

/**
 * Haversine distance on the Earth's surface. Trigonometric terms use radians,
 * and clamping the intermediate value protects against floating-point error near
 * antipodal coordinates. Longitude differences wrap naturally across +/-180 degrees.
 */
private fun distanceMeters(search: NearbySearch, latitude: Double, longitude: Double): Double {
    val startLatitude = Math.toRadians(search.latitude)
    val endLatitude = Math.toRadians(latitude)
    val halfLatitudeDelta = (endLatitude - startLatitude) / 2
    val halfLongitudeDelta = Math.toRadians(longitude - search.longitude) / 2
    val a = sin(halfLatitudeDelta) * sin(halfLatitudeDelta) +
        cos(startLatitude) * cos(endLatitude) * sin(halfLongitudeDelta) * sin(halfLongitudeDelta)
    return 2 * EARTH_RADIUS_METERS * asin(sqrt(a.coerceIn(0.0, 1.0)))
}
