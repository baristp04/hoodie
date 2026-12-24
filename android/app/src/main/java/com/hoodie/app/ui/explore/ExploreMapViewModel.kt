package com.hoodie.app.ui.explore

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hoodie.app.R
import com.hoodie.app.data.remote.ApiError
import com.hoodie.app.data.remote.dto.PlaceDto
import com.hoodie.app.data.repo.PlaceRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Map and search coordinates in WGS84, independent of Android location and map classes. */
data class ExploreCoordinates(val latitude: Double, val longitude: Double)

/** Default map area around the project's development seed places in Kadıköy. */
val DEFAULT_EXPLORE_CENTER = ExploreCoordinates(40.99, 29.03)

/** The current outcome of requesting foreground location access or a location fix. */
enum class ExploreLocationStatus {
    PERMISSION_REQUIRED,
    PERMISSION_DENIED,
    PERMISSION_SETTINGS_REQUIRED,
    LOCATING,
    LOCATION_DISABLED,
    UNAVAILABLE,
    LOCATED,
}

/** State survives view recreation. The device location and the selected search area can differ. */
data class ExploreUiState(
    val searchCenter: ExploreCoordinates = DEFAULT_EXPLORE_CENTER,
    val userLocation: ExploreCoordinates? = null,
    val isPreciseLocation: Boolean = false,
    val locationStatus: ExploreLocationStatus = ExploreLocationStatus.PERMISSION_REQUIRED,
    val places: List<PlaceDto> = emptyList(),
    /** Place whose pin was tapped; the panel below the map shows it. */
    val selectedPlaceId: Long? = null,
    val isLoading: Boolean = false,
    @StringRes val placesError: Int? = null,
) {
    val selectedPlace: PlaceDto? get() = places.firstOrNull { it.id == selectedPlaceId }

    /**
     * The server measures distances from the search center. They are the user's distance only
     * if the search was made around the user, not after "search this area" somewhere else.
     */
    val distancesAreFromUser: Boolean get() = userLocation != null && searchCenter == userLocation
}

/**
 * Loads the nearby-place list through the shared repository. Only the fragment deals
 * with Android permissions and the map camera. The state and in-flight API request
 * remain in this ViewModel when the device rotates.
 */
class ExploreMapViewModel(
    private val repository: PlaceRepository = PlaceRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(ExploreUiState())
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()
    private var nearbyJob: Job? = null

    init {
        // The map is usable before permission is granted and loads the default area.
        searchNearby(DEFAULT_EXPLORE_CENTER)
    }

    /** Retain the selected area when the user pans until they explicitly search again. */
    fun searchNearby(center: ExploreCoordinates) {
        // A new area supersedes an older request, including one initiated before a
        // location fix arrived. Cancellation prevents stale results replacing newer ones.
        nearbyJob?.cancel()
        _state.update { it.copy(searchCenter = center, places = emptyList(), selectedPlaceId = null, isLoading = true, placesError = null) }
        nearbyJob = viewModelScope.launch {
            repository.nearby(center.latitude, center.longitude)
                .onSuccess { places -> _state.update { it.copy(places = places, isLoading = false) } }
                .onFailure { error -> _state.update { it.copy(isLoading = false, placesError = messageFor(error)) } }
        }
    }

    /** Show a place in the panel, or the status texts again with null. */
    fun selectPlace(placeId: Long?) {
        _state.update { it.copy(selectedPlaceId = placeId) }
    }

    /** Update the permission status and discard any previously obtained device location. */
    fun locationPermissionMissing(denied: Boolean = false, settingsRequired: Boolean = false) {
        val previous = _state.value
        _state.update {
            it.copy(
                userLocation = null,
                isPreciseLocation = false,
                // Permanent denial is a distinct state so a second denial updates the
                // button even though permission is still absent and the search is unchanged.
                locationStatus = when {
                    settingsRequired -> ExploreLocationStatus.PERMISSION_SETTINGS_REQUIRED
                    denied -> ExploreLocationStatus.PERMISSION_DENIED
                    else -> ExploreLocationStatus.PERMISSION_REQUIRED
                },
            )
        }
        // If permission was revoked while searching around the device, stop using that
        // location and return to the public default area. A manually selected area remains.
        if (previous.userLocation != null && previous.searchCenter == previous.userLocation) {
            searchNearby(DEFAULT_EXPLORE_CENTER)
        }
    }

    fun locationStarted() {
        // A previous fix is no longer presented as current while requesting a new one.
        _state.update { it.copy(userLocation = null, isPreciseLocation = false, locationStatus = ExploreLocationStatus.LOCATING) }
    }

    fun locationUnavailable(disabled: Boolean = false) {
        _state.update {
            it.copy(
                userLocation = null,
                isPreciseLocation = false,
                locationStatus = if (disabled) ExploreLocationStatus.LOCATION_DISABLED else ExploreLocationStatus.UNAVAILABLE,
            )
        }
    }

    /** A successful fix moves the search to the supplied position, even if approximate. */
    fun locationFound(location: ExploreCoordinates, precise: Boolean) {
        _state.update {
            it.copy(userLocation = location, isPreciseLocation = precise, locationStatus = ExploreLocationStatus.LOCATED)
        }
        searchNearby(location)
    }

    /** API error bodies are for developers; only localized string resources reach the UI. */
    @StringRes
    private fun messageFor(error: Throwable): Int = when (error) {
        is ApiError.Network -> R.string.explore_error_network
        is ApiError.Http -> if (error.code >= 500) R.string.explore_error_server else R.string.explore_error_unknown
        else -> R.string.explore_error_unknown
    }
}
