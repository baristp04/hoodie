package com.hoodie.app.ui.detail

import androidx.annotation.StringRes
import com.hoodie.app.R
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// Small display helpers shared by the detail and saved places screens (Person C).

/** Turkish label of a category code from docs/API.md; unknown codes fall back to "other". */
@StringRes
fun categoryLabelRes(category: String): Int = when (category) {
    "cafe" -> R.string.add_category_cafe
    "restaurant" -> R.string.add_category_restaurant
    "park" -> R.string.add_category_park
    "museum" -> R.string.add_category_museum
    "school" -> R.string.add_category_school
    else -> R.string.add_category_other
}

/** Joins the API base URL and a relative photo path such as "/uploads/abc.jpg". */
fun photoUrl(baseUrl: String, relativePath: String): String =
    baseUrl.trimEnd('/') + "/" + relativePath.trimStart('/')

/**
 * Formats the server's ISO-8601 UTC text ("2026-12-12T09:01:44.123Z") as a short local date.
 * java.time is not used because the app supports Android 7.0 (API 24), where it is missing.
 * Returns the original text if it cannot be read.
 */
fun formatServerDate(iso: String): String = try {
    // Only the first 19 characters (up to the seconds) are needed.
    val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val date = parser.parse(iso.take(19))!!
    DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()).format(date)
} catch (_: Exception) {
    iso
}
