package com.hoodie.app.ui.saved

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hoodie.app.R
import com.hoodie.app.databinding.ItemSavedPlaceBinding
import com.hoodie.app.ui.detail.categoryLine
import com.hoodie.app.ui.detail.loadCover
import com.hoodie.app.ui.detail.ratingText

/**
 * Rows of both lists on the saved places screen: favorites and own places.
 * [onClick] receives the tapped place's id. [onOptions] is called for the three dots of an own
 * place, with that button as the anchor of the menu.
 */
class SavedPlacesAdapter(
    private val onClick: (placeId: Long) -> Unit,
    private val onOptions: (anchor: View, row: SavedRow) -> Unit,
) : ListAdapter<SavedRow, SavedPlacesAdapter.ViewHolder>(DIFF) {

    /** Holds the views of one row (ViewBinding of item_saved_place.xml). */
    class ViewHolder(val binding: ItemSavedPlaceBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSavedPlaceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val row = getItem(position)
        val context = holder.itemView.context
        with(holder.binding) {
            textName.text = row.name
            textCategory.text = categoryLine(context, row.category, row.startsAt, row.endsAt)
            textRating.text =
                ratingText(context, row.averageRating, row.reviewCount, R.string.place_rating_format)

            // A favorite added offline is marked until the server has it.
            textPending.isVisible = row.isPending

            // Only own places can be changed or deleted.
            buttonOptions.isVisible = row.isOwn
            buttonOptions.contentDescription = context.getString(R.string.saved_own_options, row.name)
            buttonOptions.setOnClickListener { onOptions(it, row) }

            imageCover.loadCover(row.coverPhotoUrl, row.category)
            root.setOnClickListener { onClick(row.id) }
        }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<SavedRow>() {
            override fun areItemsTheSame(old: SavedRow, new: SavedRow) = old.id == new.id
            override fun areContentsTheSame(old: SavedRow, new: SavedRow) = old == new
        }
    }
}
