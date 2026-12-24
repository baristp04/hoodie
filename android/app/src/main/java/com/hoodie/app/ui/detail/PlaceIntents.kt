package com.hoodie.app.ui.detail

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.hoodie.app.R
import java.util.Locale

// Implicit intents with which the detail screen hands a place over to other apps. The links
// follow Google's "Maps URLs" format, which also works in a browser and on other platforms.

/** Package name of the Google Maps app. */
const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

/** Route from the user's position to the given point. Google Maps lets the user start it. */
fun directionsIntent(latitude: Double, longitude: Double): Intent =
    Intent(Intent.ACTION_VIEW, mapsUri("dir", "destination", latitude, longitude))

/**
 * Sends a place as plain text (name, category, event time, address, rating and a map link) to any app that
 * accepts text, such as a messenger or an e-mail app.
 */
fun shareIntent(context: Context, content: DetailContent): Intent {
    val lines = buildList {
        add(context.getString(R.string.detail_share_title, content.name, context.getString(categoryLabelRes(content.category))))
        content.startsAt?.let { add(eventTimeText(it, content.endsAt)) }
        content.address?.takeIf { it.isNotBlank() }?.let(::add)
        // "No rating yet" is not worth telling somebody else.
        if (content.averageRating != null) {
            add(ratingText(context, content.averageRating, content.reviewCount, R.string.detail_rating_format).toString())
        }
        add(mapsUri("search", "query", content.latitude, content.longitude).toString())
    }
    return Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, content.name)
        .putExtra(Intent.EXTRA_TEXT, lines.joinToString("\n"))
}

/** Locale.US: the link needs a decimal point, also on a phone that writes "40,98". */
private fun mapsUri(action: String, parameter: String, latitude: Double, longitude: Double): Uri =
    String.format(Locale.US, "https://www.google.com/maps/%s/?api=1&%s=%.6f,%.6f", action, parameter, latitude, longitude).toUri()
