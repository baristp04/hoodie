package com.hoodie.app.ui.add

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.hoodie.app.R
import com.hoodie.app.data.remote.ApiError
import com.hoodie.app.data.remote.dto.CreatePlaceRequest
import com.hoodie.app.data.repo.PlaceRepository
import com.hoodie.app.ui.explore.DEFAULT_EXPLORE_CENTER
import com.hoodie.app.ui.explore.ExploreCoordinates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException

private const val MAX_NAME_LENGTH = 200
private const val MAX_ADDRESS_LENGTH = 300
private const val MAX_PHOTO_BYTES = 5 * 1024 * 1024

/** The server's category values paired with localized labels for the dropdown. */
enum class AddPlaceCategory(val apiValue: String, @StringRes val label: Int) {
    CAFE("cafe", R.string.add_category_cafe),
    RESTAURANT("restaurant", R.string.add_category_restaurant),
    PARK("park", R.string.add_category_park),
    MUSEUM("museum", R.string.add_category_museum),
    SCHOOL("school", R.string.add_category_school),
    OTHER("other", R.string.add_category_other),
}

/** Bounded, verified image bytes stay in memory across view recreation and upload retries. */
data class AddPlacePhoto(val uri: Uri, val name: String, val mediaType: String, val bytes: ByteArray)

enum class AddPlaceStage { EDITING, CREATING, UPLOADING, COMPLETE }

/** The draft, localized errors and save progress presented by the Add Place screen. */
data class AddPlaceUiState(
    val name: String = "",
    val description: String = "",
    val address: String = "",
    val category: AddPlaceCategory? = null,
    val location: ExploreCoordinates = DEFAULT_EXPLORE_CENTER,
    val userLocation: ExploreCoordinates? = null,
    val photo: AddPlacePhoto? = null,
    val isReadingPhoto: Boolean = false,
    val stage: AddPlaceStage = AddPlaceStage.EDITING,
    val createdPlaceId: Long? = null,
    @StringRes val nameError: Int? = null,
    @StringRes val categoryError: Int? = null,
    @StringRes val addressError: Int? = null,
    @StringRes val photoError: Int? = null,
    @StringRes val saveError: Int? = null,
) {
    val isSaving: Boolean get() = stage == AddPlaceStage.CREATING || stage == AddPlaceStage.UPLOADING
    val canEditDetails: Boolean get() = !isSaving && stage != AddPlaceStage.COMPLETE && createdPlaceId == null
    val canEditPhoto: Boolean get() = !isSaving && !isReadingPhoto && stage != AddPlaceStage.COMPLETE
}

/**
 * Owns form and upload state independently of the Fragment. Save the small draft
 * fields, coordinates, selected URI and confirmed place ID in SavedStateHandle;
 * never put multi-megabyte image bytes in an Android state Bundle.
 *
 * Place creation and optional photo upload are two separate API operations. Once
 * POST /places returns its ID, the form is locked and any further submit only
 * retries the photo upload for that ID. A rotation or a failed upload therefore
 * cannot cause a second place to be created by the same form.
 */
class AddPlaceViewModel(application: Application, private val savedState: SavedStateHandle) : AndroidViewModel(application) {
    private val repository = PlaceRepository()
    private val resolver = application.contentResolver
    private val _state = MutableStateFlow(
        AddPlaceUiState(
            name = savedState[NAME] ?: "",
            description = savedState[DESCRIPTION] ?: "",
            address = savedState[ADDRESS] ?: "",
            category = AddPlaceCategory.entries.firstOrNull { it.apiValue == savedState.get<String>(CATEGORY) },
            location = readCoordinates(AddPlaceNavigation.LATITUDE, AddPlaceNavigation.LONGITUDE) ?: DEFAULT_EXPLORE_CENTER,
            userLocation = readCoordinates(AddPlaceNavigation.USER_LATITUDE, AddPlaceNavigation.USER_LONGITUDE),
            createdPlaceId = savedState[AddPlaceNavigation.PLACE_ID],
            stage = if (savedState.get<Boolean>(COMPLETE) == true) AddPlaceStage.COMPLETE else AddPlaceStage.EDITING,
        ),
    )
    val state: StateFlow<AddPlaceUiState> = _state.asStateFlow()

    init {
        // A document URI can be restored after process recreation through its read
        // grant. If the provider is unavailable, the user can choose the photo again.
        savedState.get<String>(PHOTO_URI)?.toUri()?.let { uri ->
            if (_state.value.stage != AddPlaceStage.COMPLETE) loadPhoto(uri, restoring = true)
        }
    }

    private fun readCoordinates(latitudeKey: String, longitudeKey: String): ExploreCoordinates? {
        val latitude = savedState.get<Double>(latitudeKey) ?: return null
        val longitude = savedState.get<Double>(longitudeKey) ?: return null
        return ExploreCoordinates(latitude, longitude).takeIf { it.isValid() }
    }

    /** Text fields are mirrored in the saved draft so a recreated screen has the same form. */
    fun updateText(name: String, description: String, address: String) {
        if (!_state.value.canEditDetails) return
        savedState[NAME] = name
        savedState[DESCRIPTION] = description
        savedState[ADDRESS] = address
        _state.update {
            it.copy(
                name = name, description = description, address = address,
                nameError = if (name != it.name) null else it.nameError,
                addressError = if (address != it.address) null else it.addressError,
                saveError = null,
            )
        }
    }

    fun selectCategory(category: AddPlaceCategory) {
        if (!_state.value.canEditDetails) return
        savedState[CATEGORY] = category.apiValue
        _state.update { it.copy(category = category, categoryError = null, saveError = null) }
    }

    fun selectLocation(location: ExploreCoordinates) {
        if (!_state.value.canEditDetails || !location.isValid()) return
        storeLocation(location)
        _state.update { it.copy(location = location, saveError = null) }
    }

    private fun storeLocation(location: ExploreCoordinates) {
        savedState[AddPlaceNavigation.LATITUDE] = location.latitude
        savedState[AddPlaceNavigation.LONGITUDE] = location.longitude
    }

    fun selectPhoto(uri: Uri) {
        if (!_state.value.canEditPhoto) return
        loadPhoto(uri, restoring = false)
    }

    /** Read and validate on an IO dispatcher; selecting a bad replacement keeps the previous photo. */
    private fun loadPhoto(uri: Uri, restoring: Boolean) {
        _state.update { it.copy(isReadingPhoto = true, photoError = null) }
        viewModelScope.launch {
            try {
                val photo = withContext(Dispatchers.IO) { readPhoto(uri) }
                val previousUri = savedState.get<String>(PHOTO_URI)?.toUri()
                if (previousUri != uri) {
                    releasePhotoGrant()
                    // Keep only grants acquired for this draft; don't release one that
                    // another feature may already have obtained for the same document.
                    savedState[OWNS_PHOTO_GRANT] = takeReadGrant(uri)
                }
                savedState[PHOTO_URI] = uri.toString()
                _state.update { it.copy(photo = photo, isReadingPhoto = false, photoError = null, saveError = null) }
            } catch (error: PhotoSelectionException) {
                if (restoring) releasePhotoGrant()
                _state.update { it.copy(isReadingPhoto = false, photoError = error.messageRes) }
            } catch (_: IOException) {
                photoReadFailed(restoring)
            } catch (_: SecurityException) {
                photoReadFailed(restoring)
            } catch (_: IllegalArgumentException) {
                photoReadFailed(restoring)
            }
        }
    }

    private fun photoReadFailed(restoring: Boolean) {
        if (restoring) releasePhotoGrant()
        _state.update { it.copy(isReadingPhoto = false, photoError = R.string.add_error_photo_read) }
    }

    private fun takeReadGrant(uri: Uri): Boolean = try {
        if (resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }) false
        else {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            true
        }
    } catch (_: SecurityException) {
        // The provider may only supply temporary access. The already-read bytes are
        // usable for this draft, and a restored screen can request the photo again.
        false
    }

    private fun releasePhotoGrant() {
        val uri = savedState.remove<String>(PHOTO_URI)?.toUri()
        val owned = savedState.remove<Boolean>(OWNS_PHOTO_GRANT) == true
        if (uri != null && owned) {
            try {
                resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // The grant may already have been revoked in system settings.
            }
        }
    }

    fun removePhoto() {
        if (!_state.value.canEditPhoto) return
        releasePhotoGrant()
        _state.update { it.copy(photo = null, photoError = null, saveError = null) }
    }

    private class PhotoSelectionException(@StringRes val messageRes: Int) : IOException()

    /** Read at most 5 MiB; do not trust a document provider's declared size or filename. */
    private fun readPhoto(uri: Uri): AddPlacePhoto {
        val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size() + count > MAX_PHOTO_BYTES) throw PhotoSelectionException(R.string.add_error_photo_size)
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: throw PhotoSelectionException(R.string.add_error_photo_read)

        // Determine the media type from the image signature. The backend performs
        // the authoritative format checks as well as its own independent size limit.
        val mediaType = when {
            bytes.size >= 3 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte() -> "image/jpeg"
            bytes.size >= 8 && bytes.copyOfRange(0, 8).contentEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) -> "image/png"
            bytes.size >= 12 && bytes.copyOfRange(0, 4).contentEquals("RIFF".encodeToByteArray()) &&
                bytes.copyOfRange(8, 12).contentEquals("WEBP".encodeToByteArray()) -> "image/webp"
            else -> throw PhotoSelectionException(R.string.add_error_photo_type)
        }
        val name = displayName?.takeIf { it.isNotBlank() } ?: "photo.${mediaType.substringAfter('/')}"
        return AddPlacePhoto(uri, name, mediaType, bytes)
    }

    /** A second submission after partial success uploads only to the confirmed server ID. */
    fun submit() {
        val current = _state.value
        if (current.isSaving || current.isReadingPhoto || current.stage == AddPlaceStage.COMPLETE) return
        val existingId = current.createdPlaceId
        if (existingId != null) {
            val photo = current.photo ?: return
            _state.update { it.copy(stage = AddPlaceStage.UPLOADING, saveError = null) }
            viewModelScope.launch { uploadPhoto(existingId, photo) }
            return
        }

        val name = current.name.trim()
        val nameError = when {
            name.isBlank() -> R.string.add_error_name_required
            name.codePointCount(0, name.length) > MAX_NAME_LENGTH || '\u0000' in name -> R.string.add_error_name_length
            else -> null
        }
        val category = current.category
        val categoryError = if (category == null) R.string.add_error_category_required else null
        val addressError = if (current.address.codePointCount(0, current.address.length) > MAX_ADDRESS_LENGTH || '\u0000' in current.address) R.string.add_error_address_length else null
        val inputError = if (!current.location.isValid() || '\u0000' in current.description) R.string.add_error_invalid_input else null
        if (nameError != null || categoryError != null || addressError != null || inputError != null || category == null) {
            _state.update { it.copy(nameError = nameError, categoryError = categoryError, addressError = addressError, saveError = inputError) }
            return
        }

        val request = CreatePlaceRequest(
            name = name,
            description = current.description.takeIf { it.isNotBlank() },
            category = category.apiValue,
            latitude = current.location.latitude,
            longitude = current.location.longitude,
            address = current.address.takeIf { it.isNotBlank() },
        )
        _state.update { it.copy(stage = AddPlaceStage.CREATING, nameError = null, categoryError = null, addressError = null, saveError = null) }
        viewModelScope.launch {
            val created = repository.createPlace(request).getOrElse { error ->
                _state.update { it.copy(stage = AddPlaceStage.EDITING, saveError = messageFor(error, uploading = false)) }
                return@launch
            }
            // Record the ID before beginning the next API request, so it survives
            // view recreation or a process recreation following a partial save.
            savedState[AddPlaceNavigation.PLACE_ID] = created.id
            savedState[NAME] = created.name
            val location = ExploreCoordinates(created.latitude, created.longitude)
            storeLocation(location)
            _state.update { it.copy(createdPlaceId = created.id, name = created.name, location = location, stage = AddPlaceStage.UPLOADING) }
            val photo = current.photo
            if (photo == null) finishSave() else uploadPhoto(created.id, photo)
        }
    }

    private suspend fun uploadPhoto(placeId: Long, photo: AddPlacePhoto) {
        val body = photo.bytes.toRequestBody(photo.mediaType.toMediaType())
        repository.uploadPhoto(placeId, photo.name, body)
            .onSuccess { finishSave() }
            .onFailure { error -> _state.update { it.copy(stage = AddPlaceStage.EDITING, saveError = messageFor(error, uploading = true)) } }
    }

    /** The place is already saved; allow the user to leave without its optional photo. */
    fun finishWithoutPhoto() {
        val current = _state.value
        if (current.createdPlaceId != null && current.canEditPhoto) finishSave()
    }

    private fun finishSave() {
        savedState[COMPLETE] = true
        releasePhotoGrant()
        _state.update { it.copy(stage = AddPlaceStage.COMPLETE, photo = null, saveError = null, photoError = null) }
    }

    @StringRes
    private fun messageFor(error: Throwable, uploading: Boolean): Int = when (error) {
        is ApiError.Network -> if (uploading) R.string.add_error_upload_network else R.string.add_error_create_network
        is ApiError.Http -> when {
            error.code == 400 -> if (uploading) R.string.add_error_upload_invalid else R.string.add_error_invalid_input
            error.code == 404 && uploading -> R.string.add_error_upload_missing_place
            error.code >= 500 -> if (uploading) R.string.add_error_upload_server else R.string.add_error_create_server
            else -> if (uploading) R.string.add_error_upload_unknown else R.string.add_error_create_unknown
        }
        else -> if (uploading) R.string.add_error_upload_unknown else R.string.add_error_create_unknown
    }

    private fun ExploreCoordinates.isValid(): Boolean = latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0

    override fun onCleared() {
        releasePhotoGrant()
    }

    companion object {
        private const val NAME = "draftName"
        private const val DESCRIPTION = "draftDescription"
        private const val ADDRESS = "draftAddress"
        private const val CATEGORY = "draftCategory"
        private const val PHOTO_URI = "draftPhotoUri"
        private const val OWNS_PHOTO_GRANT = "draftOwnsPhotoGrant"
        private const val COMPLETE = "draftComplete"
    }
}
