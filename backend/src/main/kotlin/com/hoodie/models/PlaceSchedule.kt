package com.hoodie.models

import com.hoodie.plugins.ApiException
import io.ktor.http.HttpStatusCode
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

// Rules about when a place is open or when an event takes place (docs/API.md, "Places").
// A place has optional daily opening hours; an event has a start and an optional end instead.

/** Categories that are events: they need a start time and disappear from the map afterwards. */
val EVENT_CATEGORIES = setOf("concert", "exhibition")

/** An event without an end time counts as over this long after its start. */
private val DEFAULT_EVENT_LENGTH: Duration = Duration.ofHours(12)

private val HOUR_FORMAT = Regex("([01][0-9]|2[0-3]):[0-5][0-9]")

/** The checked values of a request; the event times are converted for the database. */
class PlaceSchedule(
    val opensAt: String?,
    val closesAt: String?,
    val startsAt: OffsetDateTime?,
    val endsAt: OffsetDateTime?,
)

/** Checks the four schedule fields of a request. Invalid combinations are answered with 400. */
fun PlaceRequest.validSchedule(): PlaceSchedule {
    val start = startsAt?.let { parseEventTime("startsAt", it) }
    val end = endsAt?.let { parseEventTime("endsAt", it) }
    if (category in EVENT_CATEGORIES) {
        if (start == null) badRequest("startsAt is required for an event")
        if (end != null && !end.isAfter(start)) badRequest("endsAt must be after startsAt")
        if (opensAt != null || closesAt != null) badRequest("An event has no opening hours")
    } else {
        if (start != null || end != null) badRequest("Only events have startsAt and endsAt")
        if ((opensAt == null) != (closesAt == null)) badRequest("Send both opensAt and closesAt or neither")
        if (listOfNotNull(opensAt, closesAt).any { !HOUR_FORMAT.matches(it) }) {
            badRequest("opensAt and closesAt must have the form HH:mm")
        }
    }
    return PlaceSchedule(opensAt, closesAt, start, end)
}

/** True when an event is over. Always false for a normal place, which has no start time. */
fun isEventOver(startsAt: OffsetDateTime?, endsAt: OffsetDateTime?, now: Instant): Boolean {
    val end = endsAt ?: startsAt?.plus(DEFAULT_EVENT_LENGTH) ?: return false
    return end.toInstant().isBefore(now)
}

/** ISO-8601 text in UTC, the form of every timestamp in the API. */
fun OffsetDateTime.toApiText(): String = toInstant().toString()

private fun parseEventTime(field: String, text: String): OffsetDateTime {
    val time = try {
        OffsetDateTime.parse(text).withOffsetSameInstant(ZoneOffset.UTC)
    } catch (_: DateTimeParseException) {
        badRequest("$field must be an ISO-8601 time such as 2026-12-30T18:00:00Z")
    }
    // Java accepts years that PostgreSQL cannot store.
    if (time.year !in 2000..2100) badRequest("$field is out of range")
    return time
}

private fun badRequest(message: String): Nothing = throw ApiException(HttpStatusCode.BadRequest, message)
