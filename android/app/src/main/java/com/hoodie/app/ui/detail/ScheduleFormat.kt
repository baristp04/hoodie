package com.hoodie.app.ui.detail

import android.content.Context
import com.hoodie.app.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// Opening hours of places and dates of events: conversion between the server's form and the
// phone's local time, and the texts shown on the screens. The rules are in docs/API.md.
//
// java.time is not used because the app supports Android 7.0 (API 24), where it is missing.

/** Categories that are events: they have dates instead of opening hours. */
private val EVENT_CATEGORIES = setOf("concert", "exhibition")

/** The server hides an event without an end time this long after its start. */
private const val DEFAULT_EVENT_MILLIS = 12 * 60 * 60 * 1000L

private val UTC: TimeZone = TimeZone.getTimeZone("UTC")

fun isEventCategory(category: String): Boolean = category in EVENT_CATEGORIES

/** Local date "2026-12-30" and time "21:00" as the server's UTC text "2026-12-30T18:00:00Z". */
fun localToServerTime(date: String, time: String): String {
    val local = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse("$date $time")!!
    return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = UTC }.format(local)
}

/** The opposite of [localToServerTime]: local date and time of the server's UTC text. */
fun serverToLocalTime(iso: String): Pair<String, String> {
    val date = parseServerTime(iso)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date) to SimpleDateFormat("HH:mm", Locale.US).format(date)
}

/** Reads the first 19 characters (up to the seconds) of the server's UTC text. */
private fun parseServerTime(iso: String): Date =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = UTC }.parse(iso.take(19))!!

/** A date in the Turkish form of [pattern], e.g. "30 Aralık 2026". */
private fun Date.turkish(pattern: String): String = SimpleDateFormat(pattern, TURKISH).format(this)

fun isEventOver(startsAt: String, endsAt: String?, now: Date = Date()): Boolean {
    val end = endsAt?.let { parseServerTime(it).time } ?: (parseServerTime(startsAt).time + DEFAULT_EVENT_MILLIS)
    return end < now.time
}

/**
 * Whether a place is open at [now] ("HH:mm"). A closing time before the opening time belongs
 * to the next day (11:00-01:00), and equal times mean that the place never closes. Texts of
 * this form sort like the times they stand for, so they can be compared directly.
 */
fun isOpenAt(opensAt: String, closesAt: String, now: String): Boolean = when {
    opensAt == closesAt -> true
    opensAt < closesAt -> now >= opensAt && now < closesAt
    else -> now >= opensAt || now < closesAt
}

/**
 * The line with the clock on the detail screen: "08:00–23:00 · Açık" for a place, or
 * "30 Aralık 2026, 21:00–23:30" for an event. Null when nothing is known.
 */
fun scheduleText(context: Context, opensAt: String?, closesAt: String?, startsAt: String?, endsAt: String?): String? {
    if (startsAt != null) {
        val text = eventTimeText(startsAt, endsAt)
        return if (isEventOver(startsAt, endsAt)) "$text · ${context.getString(R.string.schedule_event_over)}" else text
    }
    if (opensAt == null || closesAt == null) return null
    if (opensAt == closesAt) return context.getString(R.string.schedule_always_open)
    val now = SimpleDateFormat("HH:mm", Locale.US).format(Date())
    val status = if (isOpenAt(opensAt, closesAt, now)) R.string.schedule_open else R.string.schedule_closed
    return "$opensAt–$closesAt · ${context.getString(status)}"
}

/** Start and end of an event; the date is not repeated when it ends on the same day. */
fun eventTimeText(startsAt: String, endsAt: String?): String {
    val start = parseServerTime(startsAt)
    val startText = start.turkish("d MMMM yyyy, HH:mm")
    val end = endsAt?.let(::parseServerTime) ?: return startText
    val sameDay = start.turkish("yyyyMMdd") == end.turkish("yyyyMMdd")
    return if (sameDay) "$startText–${end.turkish("HH:mm")}" else "$startText – ${end.turkish("d MMMM yyyy, HH:mm")}"
}

/**
 * The category in lists and on the map panel. For an event it also says what matters now:
 * "Konser · 30 Ara 21:00" before it starts, "Sergi · Son gün: 23 Oca" while it runs, and
 * "Konser · Sona erdi" afterwards.
 */
fun categoryLine(context: Context, category: String, startsAt: String?, endsAt: String?): String {
    val label = context.getString(categoryLabelRes(category))
    if (startsAt == null) return label
    val start = parseServerTime(startsAt)
    val detail = when {
        isEventOver(startsAt, endsAt) -> context.getString(R.string.schedule_event_over)
        endsAt != null && start.before(Date()) ->
            context.getString(R.string.schedule_event_last_day, parseServerTime(endsAt).turkish("d MMM"))
        else -> start.turkish("d MMM HH:mm")
    }
    return "$label · $detail"
}
