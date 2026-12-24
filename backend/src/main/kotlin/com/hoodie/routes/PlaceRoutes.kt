package com.hoodie.routes

import com.hoodie.db.Photos
import com.hoodie.db.Places
import com.hoodie.db.Reviews
import com.hoodie.db.Users
import com.hoodie.models.EVENT_CATEGORIES
import com.hoodie.models.PhotoDto
import com.hoodie.models.PlaceDetailDto
import com.hoodie.models.PlaceDto
import com.hoodie.models.PlaceRequest
import com.hoodie.models.PlaceSchedule
import com.hoodie.models.isEventOver
import com.hoodie.models.validSchedule
import com.hoodie.plugins.ApiException
import com.hoodie.plugins.JWT_AUTH
import com.hoodie.plugins.dbQuery
import com.hoodie.plugins.userId
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.ContentType
import io.ktor.http.content.PartData
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.authenticate
import io.ktor.server.request.contentType
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import org.jetbrains.exposed.v1.core.CustomFunction
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.avg
import org.jetbrains.exposed.v1.core.between
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.core.stringLiteral
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.JavaInstantColumnType
import org.jetbrains.exposed.v1.jdbc.andWhere
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertAndGetId
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.Instant
import java.util.UUID
import javax.imageio.ImageIO
import javax.imageio.stream.MemoryCacheImageInputStream
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val DEFAULT_RADIUS_METERS = 2_000
private const val MAX_RADIUS_METERS = 20_000
private const val MAX_NEARBY_PLACES = 100
private const val EARTH_RADIUS_METERS = 6_371_000.0
private const val MAX_PLACE_NAME_LENGTH = 200
private const val MAX_PLACE_ADDRESS_LENGTH = 300
private const val MAX_PHOTO_BYTES = 5 * 1024 * 1024
private val PLACE_CATEGORIES =
    setOf("cafe", "workspace", "restaurant", "park", "museum", "school", "other") + EVENT_CATEGORIES
private val utcNow = CustomFunction("timezone", JavaInstantColumnType(), stringLiteral("UTC"), CurrentTimestamp)

/** Place routes, following docs/API.md, section "Places". */
fun Route.placeRoutes() {
    route("/places") {
        // This public route is also usable without a token. Validate parameters before
        // accessing the database, then return the same PlaceDto used by GET /favorites.
        get {
            val search = parseNearbySearch(call.request.queryParameters)
            call.respond(findNearbyPlaces(search))
        }

        // Place details with photos, rating and reviews (Person C). Public, no token needed.
        // The queries live in PlaceDetailQueries.kt.
        get("/{id}") {
            val id = call.placeId()
            val detail = dbQuery { loadPlaceDetail(id) }
                ?: throw ApiException(HttpStatusCode.NotFound, "Place not found")
            call.respond(detail)
        }

        // Only the verified token's user ID can become the creator of a place, and only the
        // creator can change or delete it.
        authenticate(JWT_AUTH) {
            post {
                val request = call.receive<PlaceRequest>()
                val name = validatePlaceRequest(request)
                val created = createPlace(request, name, request.validSchedule(), call.userId())
                call.respond(HttpStatusCode.Created, created)
            }

            // Ktor prefers this fixed path over the public "/{id}" route above.
            get("/mine") {
                val userId = call.userId()
                call.respond(dbQuery { loadOwnPlaces(userId) })
            }

            // Replaces all fields of an own place; its photos and reviews stay.
            put("/{id}") {
                val placeId = call.placeId()
                val userId = call.userId()
                val request = call.receive<PlaceRequest>()
                val name = validatePlaceRequest(request)
                val schedule = request.validSchedule()
                val updated = dbQuery {
                    requireOwnPlace(placeId, userId)
                    Places.update({ Places.id eq placeId }) { it.setPlace(request, name, schedule) }
                    loadPlaceDetail(placeId)!!
                }
                call.respond(updated)
            }

            delete("/{id}") {
                deletePlace(call.placeId(), call.userId())
                call.respond(HttpStatusCode.NoContent)
            }

            // Any authenticated user may attach a photo to an existing place.
            post("/{id}/photos") {
                val placeId = call.placeId()
                val userId = call.userId()
                // Check the target before accepting a potentially large request. Recheck
                // inside the insert transaction in case it disappears during the upload.
                dbQuery { requirePhotoTarget(placeId, userId, lockRows = false) }
                val upload = receivePhoto(call)
                call.respond(HttpStatusCode.Created, savePhoto(placeId, userId, upload))
            }
        }
    }
}

/** The place ID in the path, or 400 when it is not a number. */
private fun ApplicationCall.placeId(): Long = parameters["id"]?.toLongOrNull()
    ?: throw ApiException(HttpStatusCode.BadRequest, "Invalid place ID")

/**
 * Validate the API fields before opening a database transaction. The name is
 * trimmed so a whitespace-only value cannot create a nameless place. Length limits
 * count Unicode characters, matching PostgreSQL's varchar columns. The optional
 * text values are preserved, including null, but PostgreSQL cannot store NUL characters.
 */
private fun validatePlaceRequest(request: PlaceRequest): String {
    val name = request.name.trim()
    if (name.isEmpty() || name.codePointCount(0, name.length) > MAX_PLACE_NAME_LENGTH || '\u0000' in name) {
        throw ApiException(HttpStatusCode.BadRequest, "Name must contain 1 to $MAX_PLACE_NAME_LENGTH valid characters")
    }
    if (request.category !in PLACE_CATEGORIES) {
        throw ApiException(HttpStatusCode.BadRequest, "Unknown category")
    }
    if (!request.latitude.isFinite() || request.latitude !in -90.0..90.0) {
        throw ApiException(HttpStatusCode.BadRequest, "latitude must be between -90 and 90")
    }
    if (!request.longitude.isFinite() || request.longitude !in -180.0..180.0) {
        throw ApiException(HttpStatusCode.BadRequest, "longitude must be between -180 and 180")
    }
    val address = request.address
    if (address != null && (address.codePointCount(0, address.length) > MAX_PLACE_ADDRESS_LENGTH || '\u0000' in address)) {
        throw ApiException(HttpStatusCode.BadRequest, "Address must contain at most $MAX_PLACE_ADDRESS_LENGTH valid characters")
    }
    if (request.description?.contains('\u0000') == true) {
        throw ApiException(HttpStatusCode.BadRequest, "Description contains an invalid character")
    }
    return name
}

/** Writes the checked request fields; shared by creating and changing a place. */
private fun UpdateBuilder<*>.setPlace(request: PlaceRequest, name: String, schedule: PlaceSchedule) {
    this[Places.name] = name
    this[Places.description] = request.description
    this[Places.category] = request.category
    this[Places.latitude] = request.latitude
    this[Places.longitude] = request.longitude
    this[Places.address] = request.address
    this[Places.opensAt] = schedule.opensAt
    this[Places.closesAt] = schedule.closesAt
    this[Places.startsAt] = schedule.startsAt
    this[Places.endsAt] = schedule.endsAt
}

/**
 * Insert the place and read its persisted values in the same transaction. Lock the
 * creator row until the new foreign-key reference is stored, so a concurrent deletion
 * of that account cannot leave the insert with an invalid creator. The timestamp and
 * ID both come from the database. A new place has no rating, photos or reviews.
 */
private suspend fun createPlace(
    request: PlaceRequest,
    name: String,
    schedule: PlaceSchedule,
    userId: Long,
): PlaceDetailDto = dbQuery {
    val creator = Users.select(Users.id)
        .where { Users.id eq userId }
        .forUpdate()
        .singleOrNull() ?: throw ApiException(HttpStatusCode.Unauthorized, "Invalid or expired token")

    // The created_at column is a timestamp WITHOUT time zone. Store the database clock as
    // a UTC wall-clock value explicitly, even in a non-UTC SQL session.
    val id = Places.insertAndGetId {
        it.setPlace(request, name, schedule)
        it[createdBy] = creator[Users.id]
        it[createdAt] = utcNow
    }
    // Creation, changes and detail reads share the same response model and the same query.
    loadPlaceDetail(id.value)!!
}

/**
 * Continue only if the place exists (404) and belongs to the user (403). The row stays
 * locked until the end of the transaction that changes or deletes it.
 */
private fun requireOwnPlace(placeId: Long, userId: Long) {
    val place = Places.select(Places.createdBy).where { Places.id eq placeId }.forUpdate().singleOrNull()
        ?: throw ApiException(HttpStatusCode.NotFound, "Place not found")
    if (place[Places.createdBy].value != userId) {
        throw ApiException(HttpStatusCode.Forbidden, "Only the creator can change this place")
    }
}

/**
 * Delete an own place. The database removes its photos, reviews and favorites by itself
 * (ON DELETE CASCADE). The photo files are deleted after the commit: a failed transaction
 * must not leave a place without its files, while a leftover file does no harm.
 */
private suspend fun deletePlace(placeId: Long, userId: Long) = withContext(Dispatchers.IO + NonCancellable) {
    val fileNames = dbQuery {
        requireOwnPlace(placeId, userId)
        val names = Photos.select(Photos.filePath).where { Photos.placeId eq placeId }.map { it[Photos.filePath] }
        Places.deleteWhere { Places.id eq placeId }
        names
    }
    fileNames.forEach { name ->
        try {
            Files.deleteIfExists(Path.of("uploads").resolve(name))
        } catch (_: IOException) {
            // The place itself is gone, so the request has succeeded.
        }
    }
}

/** Reject a removed user or an unknown place. Lock both rows during the final insert. */
private fun requirePhotoTarget(placeId: Long, userId: Long, lockRows: Boolean): EntityID<Long> {
    val user = Users.select(Users.id).where { Users.id eq userId }
    val place = Places.select(Places.id).where { Places.id eq placeId }
    if (lockRows) {
        user.forUpdate()
        place.forUpdate()
    }
    if (user.empty()) throw ApiException(HttpStatusCode.Unauthorized, "Invalid or expired token")
    return place.singleOrNull()?.get(Places.id)
        ?: throw ApiException(HttpStatusCode.NotFound, "Place not found")
}

private enum class PhotoFormat(val extension: String, val mediaType: ContentType) {
    JPEG("jpg", ContentType.Image.JPEG),
    PNG("png", ContentType.Image.PNG),
    WEBP("webp", ContentType.Image.WEBP),
}

private data class UploadedPhoto(val bytes: ByteArray, val format: PhotoFormat)

/**
 * Read exactly one file part named photo. Limit the parser and the actual stream,
 * even when the client uses chunked transfer or supplies an incorrect Content-Length.
 * Nothing is written to disk until every part and the image format have been checked.
 */
private suspend fun receivePhoto(call: ApplicationCall): UploadedPhoto {
    var upload: UploadedPhoto? = null
    try {
        if (!call.request.contentType().match(ContentType.MultiPart.FormData)) {
            throw ApiException(HttpStatusCode.BadRequest, "Expected multipart/form-data")
        }
        val multipart = call.receiveMultipart(formFieldLimit = MAX_PHOTO_BYTES.toLong() + 1)
        while (true) {
            val part = multipart.readPart() ?: break
            try {
                if (part !is PartData.FileItem || part.name != "photo" || upload != null) {
                    throw ApiException(HttpStatusCode.BadRequest, "Send exactly one file in the photo part")
                }
                val bytes = part.provider().readBuffer(MAX_PHOTO_BYTES.toLong() + 1).readByteArray()
                if (bytes.size > MAX_PHOTO_BYTES) {
                    throw ApiException(HttpStatusCode.BadRequest, "Photo must be at most 5 MB")
                }
                val format = identifyPhotoFormat(bytes)
                    ?: throw ApiException(HttpStatusCode.BadRequest, "Photo must be a JPEG, PNG or WebP image")
                // Some file pickers only provide application/octet-stream or no MIME
                // type. Accept those based on the verified bytes; reject contradictory
                // or explicitly unsupported MIME types.
                val declaredType = part.contentType?.withoutParameters()
                if (declaredType != null && declaredType != ContentType.Application.OctetStream &&
                    !declaredType.match(format.mediaType)
                ) {
                    throw ApiException(HttpStatusCode.BadRequest, "Photo content type does not match its image format")
                }
                upload = UploadedPhoto(bytes, format)
            } finally {
                part.release()
            }
        }
    } catch (_: IOException) {
        // Ktor's multipart parser also throws IOException for truncated or oversized
        // input. Keep malformed client input in the contract's JSON 400 response.
        throw ApiException(HttpStatusCode.BadRequest, "Invalid multipart photo or photo exceeds 5 MB")
    } catch (_: IllegalArgumentException) {
        throw ApiException(HttpStatusCode.BadRequest, "Invalid multipart photo")
    }
    return upload ?: throw ApiException(HttpStatusCode.BadRequest, "Photo file is required")
}

/**
 * Recognize images by their bytes, not the submitted filename. ImageIO reads only
 * JPEG and PNG dimensions to reject broken headers without decompressing potentially
 * large images. Some phones append metadata after the JPEG end-of-image marker, so
 * the JPEG signature and readable header are sufficient here. PNG retains its IEND
 * check. WebP uses a RIFF container whose declared length and image chunks can be
 * checked without a decoder.
 */
private fun identifyPhotoFormat(bytes: ByteArray): PhotoFormat? = when {
    bytes.size >= 4 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte() &&
        hasReadableImageHeader(bytes) -> PhotoFormat.JPEG

    bytes.size >= 45 && bytes.copyOfRange(0, 8).contentEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) &&
        bytes.hasAscii(bytes.size - 8, "IEND") && hasReadableImageHeader(bytes) -> PhotoFormat.PNG

    isWebP(bytes) -> PhotoFormat.WEBP
    else -> null
}

/** Inspect metadata only; allocating a full raster would allow decompression bombs. */
private fun hasReadableImageHeader(bytes: ByteArray): Boolean = try {
    MemoryCacheImageInputStream(ByteArrayInputStream(bytes)).use { input ->
        val readers = ImageIO.getImageReaders(input)
        if (!readers.hasNext()) return@use false
        val reader = readers.next()
        try {
            reader.setInput(input, true, true)
            reader.getWidth(0) > 0 && reader.getHeight(0) > 0
        } finally {
            reader.dispose()
        }
    }
} catch (_: IOException) {
    false
}

/** Check the bounded RIFF container and the presence of an image or animation frame. */
private fun isWebP(bytes: ByteArray): Boolean {
    if (bytes.size < 20 || !bytes.hasAscii(0, "RIFF") || !bytes.hasAscii(8, "WEBP") ||
        bytes.littleEndianSize(4) != bytes.size.toLong() - 8
    ) return false

    var offset = 12
    var hasImage = false
    while (offset + 8 <= bytes.size) {
        val chunkSize = bytes.littleEndianSize(offset + 4)
        val next = offset + 8L + chunkSize + (chunkSize and 1L)
        if (next > bytes.size) return false
        // VP8 and VP8L have fixed header signatures. Animated extended WebP stores
        // each encoded frame inside an ANMF chunk with its own 16-byte frame header.
        hasImage = hasImage || when {
            bytes.hasAscii(offset, "VP8 ") -> chunkSize >= 10 && bytes[offset + 11] == 0x9d.toByte() &&
                bytes[offset + 12] == 0x01.toByte() && bytes[offset + 13] == 0x2a.toByte()
            bytes.hasAscii(offset, "VP8L") -> chunkSize >= 5 && bytes[offset + 8] == 0x2f.toByte()
            bytes.hasAscii(offset, "ANMF") -> chunkSize > 16
            else -> false
        }
        offset = next.toInt()
    }
    return offset == bytes.size && hasImage
}

private fun ByteArray.hasAscii(offset: Int, text: String): Boolean =
    offset >= 0 && offset + text.length <= size && text.indices.all { this[offset + it] == text[it].code.toByte() }

private fun ByteArray.littleEndianSize(offset: Int): Long =
    (0..3).sumOf { (this[offset + it].toLong() and 0xffL) shl (it * 8) }

/**
 * Save the validated bytes under a server-generated, exclusive filename. The disk
 * write is outside Exposed's retriable SQL transaction. If the insert fails, delete
 * only this upload's file. Once storage begins, finish the file/DB operation even if
 * the client disconnects so a committed photo never loses its file on cancellation.
 */
private suspend fun savePhoto(placeId: Long, userId: Long, upload: UploadedPhoto): PhotoDto =
    withContext(Dispatchers.IO + NonCancellable) {
        val directory = Files.createDirectories(Path.of("uploads"))
        val fileName = "${UUID.randomUUID()}.${upload.format.extension}"
        val file = Files.createFile(directory.resolve(fileName))
        try {
            Files.write(file, upload.bytes, StandardOpenOption.WRITE)
            dbQuery {
                val target = requirePhotoTarget(placeId, userId, lockRows = true)
                val id = Photos.insertAndGetId {
                    it[Photos.placeId] = target
                    it[filePath] = fileName
                    it[createdAt] = utcNow
                }.value
                PhotoDto(id, "/uploads/$fileName")
            }
        } catch (failure: Throwable) {
            // Keep the original error for StatusPages and attach any cleanup error.
            try {
                Files.deleteIfExists(file)
            } catch (cleanup: IOException) {
                failure.addSuppressed(cleanup)
            }
            throw failure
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

    val now = Instant.now()
    val nearby = candidates.asSequence()
        // The map shows what the user can still visit; past events stay in the other lists.
        .filter { row -> !isEventOver(row[Places.startsAt], row[Places.endsAt], now) }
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
        placeDto(
            row = row,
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
