package com.hoodie.app.ui.saved

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hoodie.app.data.local.FavoritePlaceEntity
import com.hoodie.app.data.repo.FavoriteRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Result of a manual or automatic sync, shown once as a message. */
enum class SyncResult { DONE, FAILED }

/**
 * State holder of SavedPlacesFragment; it survives screen rotation. Owner: Person C.
 *
 * The list is read from Room only, so it appears immediately and also works offline.
 * Each time the screen opens, a sync is started in the background; when it succeeds Room
 * changes and the list updates by itself, when it fails the device copy simply stays.
 */
class SavedPlacesViewModel : ViewModel() {

    private val repository = FavoriteRepository.instance

    /** `null` until Room answers for the first time, so the screen does not flash "empty". */
    val places: StateFlow<List<FavoritePlaceEntity>?> = repository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncResults = Channel<SyncResult>(Channel.BUFFERED)
    val syncResults: Flow<SyncResult> = _syncResults.receiveAsFlow()

    init {
        // Quiet sync on open: only a failure is worth telling the user about.
        sync(announceSuccess = false)
    }

    /** Pushes unsent changes and refreshes the list from the server. */
    fun sync(announceSuccess: Boolean = true) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            val result = repository.sync()
            _isSyncing.value = false
            if (result.isFailure) {
                _syncResults.send(SyncResult.FAILED)
            } else if (announceSuccess) {
                _syncResults.send(SyncResult.DONE)
            }
        }
    }
}
