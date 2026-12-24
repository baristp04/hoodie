package com.hoodie.app.ui.saved

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hoodie.app.R
import com.hoodie.app.data.local.FavoritePlaceEntity
import com.hoodie.app.databinding.ItemSavedPlaceBinding
import com.hoodie.app.ui.detail.categoryLabelRes
import com.hoodie.app.ui.detail.loadCover
import com.hoodie.app.ui.detail.ratingText

/**
 * Rows of the saved places list. Owner: Person C.
 * [onClick] receives the tapped place's id; the fragment opens its detail screen with it.
 */
class SavedPlacesAdapter(
    private val onClick: (placeId: Long) -> Unit,
) : ListAdapter<FavoritePlaceEntity, SavedPlacesAdapter.ViewHolder>(DIFF) {

    /** Holds the views of one row (ViewBinding of item_saved_place.xml). */
    class ViewHolder(val binding: ItemSavedPlaceBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSavedPlaceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val place = getItem(position)
        val context = holder.itemView.context
        with(holder.binding) {
            textName.text = place.name
            textCategory.setText(categoryLabelRes(place.category))
            textRating.text =
                ratingText(context, place.averageRating, place.reviewCount, R.string.place_rating_format)

            // A favorite added offline is marked until the server has it.
            textPending.visibility =
                if (place.syncState == FavoritePlaceEntity.SYNC_PENDING_ADD) View.VISIBLE else View.GONE

            imageCover.loadCover(place.coverPhotoUrl, place.category)
            root.setOnClickListener { onClick(place.id) }
        }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<FavoritePlaceEntity>() {
            override fun areItemsTheSame(old: FavoritePlaceEntity, new: FavoritePlaceEntity) = old.id == new.id
            override fun areContentsTheSame(old: FavoritePlaceEntity, new: FavoritePlaceEntity) = old == new
        }
    }
}
