package com.hoodie.app.ui.detail

import android.content.Context
import android.content.res.ColorStateList
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import coil3.dispose
import coil3.load
import com.google.android.material.color.MaterialColors
import com.hoodie.app.BuildConfig
import com.hoodie.app.R
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// Small display helpers shared by the map panel, detail and saved places screens (Person C).

/**
 * All texts of the app are Turkish, so numbers and dates are written the Turkish way
 * ("4,6", "14 Mayıs 2025") regardless of the device language.
 */
val TURKISH: Locale = Locale.forLanguageTag("tr-TR")

/** Turkish label of a category code from docs/API.md; unknown codes fall back to "other". */
@StringRes
fun categoryLabelRes(category: String): Int = when (category) {
    "cafe" -> R.string.add_category_cafe
    "workspace" -> R.string.add_category_workspace
    "concert" -> R.string.add_category_concert
    "exhibition" -> R.string.add_category_exhibition
    "restaurant" -> R.string.add_category_restaurant
    "park" -> R.string.add_category_park
    "museum" -> R.string.add_category_museum
    "school" -> R.string.add_category_school
    else -> R.string.add_category_other
}

/** Icon of a category code, used on map pins and in place of a missing photo. */
@DrawableRes
fun categoryIconRes(category: String): Int = when (category) {
    "cafe" -> R.drawable.ic_category_cafe
    "workspace" -> R.drawable.ic_category_workspace
    "concert" -> R.drawable.ic_category_concert
    "exhibition" -> R.drawable.ic_category_exhibition
    "restaurant" -> R.drawable.ic_category_restaurant
    "park" -> R.drawable.ic_category_park
    "museum" -> R.drawable.ic_category_museum
    "school" -> R.drawable.ic_category_school
    else -> R.drawable.ic_location_filled
}

/**
 * Rating line such as "4,6 ★ · 12 yorum". The number is dark and the star amber; the rest
 * keeps the color of the TextView. [format] is a string with the number (%1$s), a star and
 * the review count (%2$d). Without reviews it is the text "no rating yet".
 */
fun ratingText(context: Context, average: Double?, reviewCount: Int, @StringRes format: Int): CharSequence {
    if (average == null) return context.getString(R.string.place_rating_none)
    val number = String.format(TURKISH, "%.1f", average)
    val text = SpannableString(context.getString(format, number, reviewCount))
    fun color(part: String, color: Int) {
        val start = text.indexOf(part)
        if (start >= 0) {
            text.setSpan(ForegroundColorSpan(color), start, start + part.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
    color(number, MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, 0))
    color("★", ContextCompat.getColor(context, R.color.hoodie_amber))
    return text
}

/**
 * Shows the cover photo of a place, or the icon of its category when it has no photo or the
 * photo cannot be loaded (e.g. offline). [photoPath] is the relative path from the server.
 */
fun ImageView.loadCover(photoPath: String?, category: String) {
    // List rows are recycled: stop a running load that belongs to the previous place.
    dispose()
    fun showCategoryIcon() {
        scaleType = ImageView.ScaleType.CENTER
        imageTintList = ColorStateList.valueOf(
            MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant),
        )
        setImageResource(categoryIconRes(category))
    }
    if (photoPath == null) {
        showCategoryIcon()
        return
    }
    // Remove what the icon needs, otherwise the photo would be tinted gray.
    scaleType = ImageView.ScaleType.CENTER_CROP
    imageTintList = null
    setImageDrawable(null)
    load(photoUrl(BuildConfig.API_BASE_URL, photoPath)) {
        listener(onError = { _, _ -> showCategoryIcon() })
    }
}

/** Joins the API base URL and a relative photo path such as "/uploads/abc.jpg". */
fun photoUrl(baseUrl: String, relativePath: String): String =
    baseUrl.trimEnd('/') + "/" + relativePath.trimStart('/')

/**
 * Formats the server's ISO-8601 UTC text ("2026-12-12T09:01:44.123Z") as a local date
 * such as "12 Aralık 2026".
 * java.time is not used because the app supports Android 7.0 (API 24), where it is missing.
 * Returns the original text if it cannot be read.
 */
fun formatServerDate(iso: String): String = try {
    // Only the first 19 characters (up to the seconds) are needed.
    val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val date = parser.parse(iso.take(19))!!
    SimpleDateFormat("d MMMM yyyy", TURKISH).format(date)
} catch (_: Exception) {
    iso
}
