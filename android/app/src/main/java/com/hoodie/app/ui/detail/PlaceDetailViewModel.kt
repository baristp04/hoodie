package com.hoodie.app.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hoodie.app.data.local.FavoritePlaceEntity
import com.hoodie.app.data.remote.ApiError
import com.hoodie.app.data.remote.dto.PlaceDetailDto
import com.hoodie.app.data.remote.dto.ReviewDto
import com.hoodie.app.data.repo.FavoriteOutcome
import com.hoodie.app.data.repo.FavoriteRepository
import com.hoodie.app.data.repo.PlaceRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Why a request failed, reduced to what the screen needs to pick a Turkish message. */
enum class FailureKind { NETWORK, NOT_FOUND, SERVER, UNKNOWN }

/** What the detail screen shows. It is built from the server's detail or from the Room copy. */
data class DetailContent(
    val name: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    val description: String?,
    val averageRating: Double?,
    val reviewCount: Int,
    val coverPhotoPath: String?,
    val creatorName: String?,
    val reviews: List<ReviewDto>,
    /** True when the server could not be reached and the stored favorite copy is shown. */
    val isOfflineCopy: Boolean,
    /** The row written to Room when the user taps the favorite button. */
    val favoriteTemplate: FavoritePlaceEntity,
    /** Opening hours of a place or dates of an event, as in PlaceDto. */
    val opensAt: String? = null,
    val closesAt: String? = null,
    val startsAt: String? = null,
    val endsAt: String? = null,
)

/** The three states of the screen. */
sealed interface DetailUiState {
    data object Loading : DetailUiState
    data class Content(val content: DetailContent) : DetailUiState
    data class Error(val kind: FailureKind) : DetailUiState
}

/** One-time messages for the screen (shown as a snackbar once, not on rotation). */
sealed interface DetailEvent {
    data class FavoriteChanged(val added: Boolean, val outcome: FavoriteOutcome) : DetailEvent
    data object ReviewPosted : DetailEvent
    data object RatingMissing : DetailEvent
    data object CommentTooLong : DetailEvent
    data class ReviewFailed(val kind: FailureKind) : DetailEvent
}

private const val MAX_COMMENT_LENGTH = 1000

/**
 * State holder of PlaceDetailFragment; it survives screen rotation. Owner: Person C.
 *
 * The place id comes from the navigation argument "placeId". Fragment arguments are
 * available in the SavedStateHandle, so no factory is needed.
 */
class PlaceDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val placeId: Long = savedStateHandle["placeId"]
        ?: error("PlaceDetailFragment needs the \"placeId\" argument")

    private val places = PlaceRepository()
    private val favorites = FavoriteRepository.instance

    private val _state = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    /** Follows Room, so the heart button is right even offline and after a sync. */
    val isFavorite: StateFlow<Boolean> = favorites.isFavorite(placeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _isSending = MutableStateFlow(false)
    /** True while a review is being sent; the screen disables the send button. */
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _events = Channel<DetailEvent>(Channel.BUFFERED)
    val events: Flow<DetailEvent> = _events.receiveAsFlow()

    init {
        load(showSpinner = true)
    }

    /** Loads the place; also used by the retry button. */
    fun retry() = load(showSpinner = true)

    private fun load(showSpinner: Boolean) {
        viewModelScope.launch {
            if (showSpinner) _state.value = DetailUiState.Loading
            places.placeDetail(placeId)
                .onSuccess { _state.value = DetailUiState.Content(it.toContent()) }
                .onFailure { error ->
                    // With no connection a favorite can still be shown from the stored copy.
                    val cached = if (error is ApiError.Network) favorites.getCached(placeId) else null
                    _state.value = if (cached != null) {
                        DetailUiState.Content(cached.toContent())
                    } else if (!showSpinner && _state.value is DetailUiState.Content) {
                        _state.value // quiet refresh failed: keep what is on screen
                    } else {
                        DetailUiState.Error(error.toFailureKind())
                    }
                }
        }
    }

    /** Adds the place to the favorites, or removes it when it already is one. */
    fun toggleFavorite() {
        val content = (_state.value as? DetailUiState.Content)?.content ?: return
        val add = !isFavorite.value
        viewModelScope.launch {
            val outcome = favorites.setFavorite(content.favoriteTemplate, add)
            _events.send(DetailEvent.FavoriteChanged(add, outcome))
        }
    }

    /** Validates and sends a review, then reloads the place so the new review appears. */
    fun submitReview(rating: Int, comment: String?) {
        if (_isSending.value) return
        if (rating !in 1..5) {
            _events.trySend(DetailEvent.RatingMissing)
            return
        }
        if ((comment?.trim()?.length ?: 0) > MAX_COMMENT_LENGTH) {
            _events.trySend(DetailEvent.CommentTooLong)
            return
        }
        viewModelScope.launch {
            _isSending.value = true
            places.addReview(placeId, rating, comment)
                .onSuccess {
                    _events.send(DetailEvent.ReviewPosted)
                    load(showSpinner = false)
                }
                .onFailure { _events.send(DetailEvent.ReviewFailed(it.toFailureKind())) }
            _isSending.value = false
        }
    }
}

private fun Throwable.toFailureKind(): FailureKind = when {
    this is ApiError.Network -> FailureKind.NETWORK
    this is ApiError.Http && code == 404 -> FailureKind.NOT_FOUND
    this is ApiError.Http && code >= 500 -> FailureKind.SERVER
    else -> FailureKind.UNKNOWN
}

private fun PlaceDetailDto.toContent() = DetailContent(
    name = name,
    category = category,
    latitude = latitude,
    longitude = longitude,
    address = address,
    description = description,
    averageRating = averageRating,
    reviewCount = reviewCount,
    coverPhotoPath = photos.firstOrNull()?.url,
    creatorName = createdBy.displayName,
    reviews = reviews,
    isOfflineCopy = false,
    favoriteTemplate = FavoritePlaceEntity(
        id = id,
        name = name,
        category = category,
        latitude = latitude,
        longitude = longitude,
        address = address,
        averageRating = averageRating,
        reviewCount = reviewCount,
        coverPhotoUrl = photos.firstOrNull()?.url,
        savedAt = 0, // set by FavoriteRepository when the row is stored
        opensAt = opensAt,
        closesAt = closesAt,
        startsAt = startsAt,
        endsAt = endsAt,
    ),
    opensAt = opensAt,
    closesAt = closesAt,
    startsAt = startsAt,
    endsAt = endsAt,
)

private fun FavoritePlaceEntity.toContent() = DetailContent(
    name = name,
    category = category,
    latitude = latitude,
    longitude = longitude,
    address = address,
    description = null,
    averageRating = averageRating,
    reviewCount = reviewCount,
    coverPhotoPath = coverPhotoUrl,
    creatorName = null,
    reviews = emptyList(),
    isOfflineCopy = true,
    favoriteTemplate = this,
    opensAt = opensAt,
    closesAt = closesAt,
    startsAt = startsAt,
    endsAt = endsAt,
)
