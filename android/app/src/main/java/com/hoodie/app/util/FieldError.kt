package com.hoodie.app.util

import androidx.annotation.StringRes
import com.google.android.material.textfield.TextInputLayout

/**
 * Shows an error message under the field, or removes it with null.
 *
 * Setting only `error = null` hides the text but keeps its empty line below the field.
 * isErrorEnabled = false removes that line as well, so the form returns to its normal spacing.
 */
fun TextInputLayout.showError(@StringRes message: Int?) {
    error = message?.let(context::getString)
    isErrorEnabled = message != null
}
