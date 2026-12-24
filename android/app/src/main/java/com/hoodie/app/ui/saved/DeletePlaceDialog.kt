package com.hoodie.app.ui.saved

import android.app.Dialog
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hoodie.app.R

/**
 * Asks before an own place is deleted. It is a DialogFragment, so the question stays open when
 * the device is rotated. The answer "delete" is sent as the fragment result [RESULT], which
 * holds the place's id under [PLACE_ID].
 */
class DeletePlaceDialog : DialogFragment() {

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.saved_delete_title)
            .setMessage(getString(R.string.saved_delete_message, requireArguments().getString(NAME)))
            .setNegativeButton(R.string.saved_delete_cancel, null)
            .setPositiveButton(R.string.saved_own_delete) { _, _ ->
                setFragmentResult(RESULT, bundleOf(PLACE_ID to requireArguments().getLong(PLACE_ID)))
            }
            .create()

    companion object {
        const val RESULT = "deletePlace"
        const val PLACE_ID = "placeId"
        private const val NAME = "name"

        fun newInstance(placeId: Long, name: String) = DeletePlaceDialog().apply {
            arguments = bundleOf(PLACE_ID to placeId, NAME to name)
        }
    }
}
