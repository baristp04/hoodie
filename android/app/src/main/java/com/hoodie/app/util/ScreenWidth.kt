package com.hoodie.app.util

import android.content.Context
import android.view.View
import androidx.core.view.updatePaddingRelative

/** Forms and texts do not get wider than this; longer lines are hard to read. */
private const val MAX_CONTENT_WIDTH_DP = 600

/** Below this width (in dp, divided by the font scale) long words no longer fit side by side. */
private const val CRAMPED_WIDTH_DP = 270

/**
 * Keeps the content of this view at most [MAX_CONTENT_WIDTH_DP] wide and centered, by adding
 * the remaining width of the window to its side padding. On a phone held upright nothing
 * changes. The view itself still fills the width, so its background and scrolling do as well.
 *
 * Call it once per created view. A rotation or a resized window recreates the Activity, so
 * the padding is then calculated again for the new width.
 */
fun View.limitContentWidth() {
    val extraWidthDp = resources.configuration.screenWidthDp - MAX_CONTENT_WIDTH_DP
    if (extraWidthDp <= 0) return
    val side = (extraWidthDp / 2 * resources.displayMetrics.density).toInt()
    updatePaddingRelative(start = paddingStart + side, end = paddingEnd + side)
}

/**
 * True if the window is narrow for the font size the user chose, e.g. a 320dp wide phone with
 * a font scale of 1.3. Layouts then stack or shrink texts that would be cut off or broken
 * in the middle of a word. There is no resource qualifier for the font scale.
 */
fun Context.isWidthCramped(): Boolean = with(resources.configuration) {
    screenWidthDp / fontScale < CRAMPED_WIDTH_DP
}
