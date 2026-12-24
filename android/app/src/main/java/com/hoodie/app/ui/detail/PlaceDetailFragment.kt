package com.hoodie.app.ui.detail

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.color.MaterialColors
import com.google.android.material.divider.MaterialDividerItemDecoration
import com.google.android.material.snackbar.Snackbar
import com.hoodie.app.R
import com.hoodie.app.data.repo.FavoriteOutcome
import com.hoodie.app.databinding.FragmentPlaceDetailBinding
import com.hoodie.app.util.limitContentWidth
import kotlinx.coroutines.launch

/**
 * Place detail screen: information, cover photo, rating, reviews, a form to write a review,
 * the favorite button, directions in Google Maps and sharing the place with another app. Owner: Person C.
 *
 * The place id arrives as the navigation argument "placeId" (the ViewModel reads it).
 * The screen has three states (loading, error with retry, content) driven by the ViewModel.
 */
class PlaceDetailFragment : Fragment() {

    // ViewBinding: the layout only lives between onCreateView and onDestroyView,
    // so it is set to null in onDestroyView to avoid a memory leak.
    private var _binding: FragmentPlaceDetailBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PlaceDetailViewModel by viewModels()
    private val reviewAdapter = ReviewAdapter()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentPlaceDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.detailColumn.limitContentWidth()

        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = reviewAdapter
        // Thin line between two reviews, but not after the last one.
        binding.recycler.addItemDecoration(
            MaterialDividerItemDecoration(requireContext(), MaterialDividerItemDecoration.VERTICAL).apply {
                isLastItemDecorated = false
            },
        )

        binding.buttonBack.setOnClickListener { findNavController().navigateUp() }
        // The round buttons lie over the cover photo and scroll away together with it.
        binding.scrollContent.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, scrollY, _, _ ->
                binding.floatingButtons.translationY = -scrollY.toFloat()
            },
        )

        binding.buttonRetry.setOnClickListener { viewModel.retry() }
        binding.buttonFavorite.setOnClickListener { viewModel.toggleFavorite() }
        // Both only need the stored coordinates, so they also work with the offline copy.
        binding.buttonDirections.setOnClickListener { shownContent()?.let(::openDirections) }
        binding.buttonShare.setOnClickListener { shownContent()?.let(::sharePlace) }
        binding.buttonSendReview.setOnClickListener {
            // A RatingBar with step 1 reports 0.0 when nothing is chosen; the ViewModel rejects 0.
            viewModel.submitReview(
                rating = binding.ratingInput.rating.toInt(),
                comment = binding.editComment.text?.toString(),
            )
        }

        // Collect the ViewModel's flows only while the screen is at least STARTED.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.isFavorite.collect(::renderFavoriteButton) }
                launch { viewModel.isSending.collect { binding.buttonSendReview.isEnabled = !it } }
                launch { viewModel.events.collect(::handleEvent) }
            }
        }
    }

    /** Shows exactly one of: progress, error message, content. */
    private fun render(state: DetailUiState) {
        binding.progress.visibility = if (state is DetailUiState.Loading) View.VISIBLE else View.GONE
        binding.errorGroup.visibility = if (state is DetailUiState.Error) View.VISIBLE else View.GONE
        binding.scrollContent.visibility = if (state is DetailUiState.Content) View.VISIBLE else View.GONE
        // Back is always available; there is nothing to share or to mark as favorite until the
        // place is loaded.
        binding.placeActions.isVisible = state is DetailUiState.Content

        when (state) {
            is DetailUiState.Loading -> Unit
            is DetailUiState.Error -> binding.textError.setText(
                when (state.kind) {
                    FailureKind.NETWORK -> R.string.detail_error_network
                    FailureKind.NOT_FOUND -> R.string.detail_error_not_found
                    FailureKind.SERVER -> R.string.detail_error_server
                    FailureKind.UNKNOWN -> R.string.detail_error_unknown
                },
            )
            is DetailUiState.Content -> renderContent(state.content)
        }
    }

    private fun renderContent(content: DetailContent) = with(binding) {
        textName.text = content.name
        textCategory.setText(categoryLabelRes(content.category))
        textRating.text =
            ratingText(requireContext(), content.averageRating, content.reviewCount, R.string.detail_rating_format)

        // Optional fields: hide the view instead of showing an empty line.
        bindOptionalText(textAddress, content.address)
        bindOptionalText(
            textSchedule,
            scheduleText(requireContext(), content.opensAt, content.closesAt, content.startsAt, content.endsAt),
        )
        bindOptionalText(textDescription, content.description)
        bindOptionalText(textCreatedBy, content.creatorName?.let { getString(R.string.detail_created_by, it) })

        imageCover.loadCover(content.coverPhotoPath, content.category)

        // In the offline copy there are no reviews to show and a review cannot be sent.
        textOfflineNotice.visibility = if (content.isOfflineCopy) View.VISIBLE else View.GONE
        reviewForm.visibility = if (content.isOfflineCopy) View.GONE else View.VISIBLE
        textReviewsEmpty.visibility =
            if (content.reviews.isEmpty() && !content.isOfflineCopy) View.VISIBLE else View.GONE
        reviewAdapter.submitList(content.reviews)
    }

    private fun bindOptionalText(view: android.widget.TextView, text: String?) {
        view.text = text.orEmpty()
        view.visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
    }

    /** The place on the screen, or null while it is loading or could not be loaded. */
    private fun shownContent(): DetailContent? =
        (viewModel.state.value as? DetailUiState.Content)?.content

    /**
     * Opens the route in the Google Maps app. Without that app the same link is opened by any
     * app that can show it, usually the browser.
     */
    private fun openDirections(content: DetailContent) {
        val intent = directionsIntent(content.latitude, content.longitude)
        try {
            startActivity(Intent(intent).setPackage(GOOGLE_MAPS_PACKAGE))
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                Snackbar.make(binding.root, R.string.detail_error_no_app, Snackbar.LENGTH_LONG).show()
            }
        }
    }

    /** The system's share sheet lets the user choose the app; it also handles "no app found". */
    private fun sharePlace(content: DetailContent) {
        startActivity(Intent.createChooser(shareIntent(requireContext(), content), getString(R.string.detail_button_share)))
    }

    /** Filled green heart = favorite, outlined dark heart = not one. */
    private fun renderFavoriteButton(isFavorite: Boolean) = with(binding.buttonFavorite) {
        setImageResource(if (isFavorite) R.drawable.ic_favorite_filled else R.drawable.ic_favorite)
        imageTintList = ColorStateList.valueOf(
            MaterialColors.getColor(
                this,
                if (isFavorite) androidx.appcompat.R.attr.colorPrimary
                else com.google.android.material.R.attr.colorOnSurface,
            ),
        )
        // The button has no text, so screen readers read what a tap will do.
        contentDescription = getString(
            if (isFavorite) R.string.detail_button_favorite_remove else R.string.detail_button_favorite_add,
        )
    }

    /** Turns one-time ViewModel events into snackbar messages. */
    private fun handleEvent(event: DetailEvent) {
        val message = when (event) {
            is DetailEvent.FavoriteChanged -> when {
                event.outcome == FavoriteOutcome.QUEUED_OFFLINE -> R.string.detail_favorite_queued
                event.added -> R.string.detail_favorite_added
                else -> R.string.detail_favorite_removed
            }
            DetailEvent.ReviewPosted -> {
                // The review is stored: clear the form for the next one.
                binding.ratingInput.rating = 0f
                binding.editComment.setText("")
                R.string.detail_review_posted
            }
            DetailEvent.RatingMissing -> R.string.detail_review_error_rating
            DetailEvent.CommentTooLong -> R.string.detail_review_error_length
            is DetailEvent.ReviewFailed -> when (event.kind) {
                FailureKind.NETWORK -> R.string.detail_review_error_network
                FailureKind.SERVER -> R.string.detail_review_error_server
                else -> R.string.detail_review_error_unknown
            }
        }
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
