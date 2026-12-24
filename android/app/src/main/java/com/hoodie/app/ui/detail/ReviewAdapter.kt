package com.hoodie.app.ui.detail

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hoodie.app.R
import com.hoodie.app.data.remote.dto.ReviewDto
import com.hoodie.app.databinding.ItemReviewBinding

/**
 * Shows the reviews of a place, newest first (the server already sorts them).
 * Owner: Person C. ListAdapter compares the old and the new list with DiffUtil, so only
 * the rows that really changed are redrawn when a review is added.
 */
class ReviewAdapter : ListAdapter<ReviewDto, ReviewAdapter.ViewHolder>(DIFF) {

    /** Holds the views of one row (ViewBinding of item_review.xml). */
    class ViewHolder(val binding: ItemReviewBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemReviewBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val review = getItem(position)
        val context = holder.itemView.context
        with(holder.binding) {
            textAuthor.text = review.author.displayName
            rating.rating = review.rating.toFloat()
            rating.contentDescription = context.getString(R.string.detail_review_item_rating, review.rating)
            textDate.text = formatServerDate(review.createdAt)
            // A rating-only review has no comment: hide the empty text view.
            textComment.text = review.comment.orEmpty()
            textComment.visibility = if (review.comment.isNullOrBlank()) View.GONE else View.VISIBLE
        }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<ReviewDto>() {
            override fun areItemsTheSame(old: ReviewDto, new: ReviewDto) = old.id == new.id
            override fun areContentsTheSame(old: ReviewDto, new: ReviewDto) = old == new
        }
    }
}
