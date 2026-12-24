package com.hoodie.app.ui.saved

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hoodie.app.R
import com.hoodie.app.data.local.FavoritePlaceEntity
import com.hoodie.app.data.remote.ApiError
import com.hoodie.app.data.remote.dto.PlaceDto
import com.hoodie.app.data.remote.dto.UserDto
import com.hoodie.app.data.repo.AuthRepository
import com.hoodie.app.data.repo.FavoriteRepository
import com.hoodie.app.data.repo.PlaceRepository
import com.hoodie.app.util.TokenStore
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The tabs of the screen, in the order in which they are shown. */
enum class SavedTab(@StringRes val label: Int) {
    FAVORITES(R.string.saved_tab_favorites),
    OWN(R.string.saved_tab_own),
}

/** One row of either list. */
data class SavedRow(
    val id: Long,
    val name: String,
    val category: String,
    val averageRating: Double?,
    val reviewCount: Int,
    val coverPhotoUrl: String?,
    val startsAt: String?,
    val endsAt: String?,
    /** A favorite that the server does not know yet. */
    val isPending: Boolean = false,
    /** Added by the user, who may therefore change and delete it. */
    val isOwn: Boolean = false,
)

/** The selected tab with its rows; `null` rows are still loading, or could not be loaded. */
data class SavedUiState(
    val tab: SavedTab = SavedTab.FAVORITES,
    val rows: List<SavedRow>? = null,
    val loadFailed: Boolean = false,
)

/**
 * State holder of SavedPlacesFragment; it survives screen rotation.
 *
 * The favorites are read from Room only, so they appear immediately and also work offline.
 * Each time the screen opens, a sync is started in the background; when it succeeds Room
 * changes and the list updates by itself, when it fails the device copy simply stays.
 *
 * The own places always come from the server: they can only be changed and deleted there.
 */
class SavedPlacesViewModel(private val savedState: SavedStateHandle) : ViewModel() {

    private data class OwnPlaces(val places: List<PlaceDto>? = null, val failed: Boolean = false)

    private val favorites = FavoriteRepository.instance
    private val places = PlaceRepository()
    private val ownPlaces = MutableStateFlow(OwnPlaces())

    /** The signed-in user for the profile at the top; also available offline. */
    val user: StateFlow<UserDto?> = TokenStore.user

    /** Rows stay `null` until Room or the server answers, so the screen does not flash "empty". */
    val state: StateFlow<SavedUiState> =
        combine(savedState.getStateFlow(TAB, SavedTab.FAVORITES), favorites.favorites, ownPlaces) { tab, saved, own ->
            when (tab) {
                SavedTab.FAVORITES -> SavedUiState(tab, saved.map { it.toRow() })
                SavedTab.OWN -> SavedUiState(tab, own.places?.map { it.toRow() }, own.failed && own.places == null)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SavedUiState(savedState[TAB] ?: SavedTab.FAVORITES))

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    // String resources of one-time messages, shown as a snackbar.
    private val _messages = Channel<Int>(Channel.BUFFERED)
    val messages: Flow<Int> = _messages.receiveAsFlow()

    init {
        // Quiet sync on open: only a failure is worth telling the user about.
        sync(announceSuccess = false)
        // An own place was changed or deleted; it may also be one of the favorites.
        viewModelScope.launch {
            PlaceRepository.changes.collect {
                loadOwnPlaces()
                favorites.sync()
            }
        }
    }

    fun selectTab(tab: SavedTab) {
        savedState[TAB] = tab
    }

    /** Pushes unsent changes and refreshes both lists from the server. */
    fun sync(announceSuccess: Boolean = true) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            // A failure of the own places is shown in place of their list, not as a message.
            loadOwnPlaces()
            val result = favorites.sync()
            _isSyncing.value = false
            if (result.isFailure) {
                _messages.send(R.string.saved_sync_failed)
            } else if (announceSuccess) {
                _messages.send(R.string.saved_sync_done)
            }
        }
    }

    /** Places that were loaded before stay visible when a later refresh fails. */
    private suspend fun loadOwnPlaces() {
        ownPlaces.update { it.copy(failed = false) }
        places.ownPlaces()
            .onSuccess { ownPlaces.value = OwnPlaces(it) }
            .onFailure { ownPlaces.update { it.copy(failed = true) } }
    }

    /** Deletes an own place after the user has confirmed it. */
    fun deletePlace(placeId: Long) {
        viewModelScope.launch {
            val error = places.deletePlace(placeId).exceptionOrNull()
            // 404: it was already deleted, e.g. on another phone.
            if (error == null || (error is ApiError.Http && error.code == 404)) {
                ownPlaces.update { own -> own.copy(places = own.places?.filter { it.id != placeId }) }
                _messages.send(R.string.saved_delete_done)
            } else {
                _messages.send(R.string.saved_delete_failed)
            }
        }
    }

    /** MainActivity opens the login screen as soon as the token is gone. */
    fun logout() = AuthRepository().logout()

    private companion object {
        const val TAB = "savedTab"
    }
}

private fun FavoritePlaceEntity.toRow() = SavedRow(
    id = id,
    name = name,
    category = category,
    averageRating = averageRating,
    reviewCount = reviewCount,
    coverPhotoUrl = coverPhotoUrl,
    startsAt = startsAt,
    endsAt = endsAt,
    isPending = syncState == FavoritePlaceEntity.SYNC_PENDING_ADD,
)

private fun PlaceDto.toRow() = SavedRow(
    id = id,
    name = name,
    category = category,
    averageRating = averageRating,
    reviewCount = reviewCount,
    coverPhotoUrl = coverPhotoUrl,
    startsAt = startsAt,
    endsAt = endsAt,
    isOwn = true,
)
