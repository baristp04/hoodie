package com.hoodie.app.data.repo

import com.hoodie.app.data.remote.ApiClient
import com.hoodie.app.data.remote.apiCall
import com.hoodie.app.data.remote.dto.CreatePlaceRequest
import com.hoodie.app.data.remote.dto.CreatedPlaceDto
import com.hoodie.app.data.remote.dto.PhotoDto
import com.hoodie.app.data.remote.dto.PlaceDto
import okhttp3.MultipartBody
import okhttp3.RequestBody

/**
 * Listing, detail, creating places, uploading photos and posting reviews.
 * Owners: Person B (list, create, photos) and Person C (detail, reviews, added after B's first push).
 *
 * The repository layer hides from the ViewModels where the data comes from
 * (network or local database), so screens only ask for results.
 *
 * TODO: Add place detail and review calls as those
 * endpoints are implemented by their respective owners.
 */
class PlaceRepository {

    /**
     * Gets the places around the requested coordinates for the map ViewModel.
     * An empty list is a successful search. apiCall wraps network and HTTP failures
     * using the shared ApiError types so the screen can select a localized message.
     */
    suspend fun nearby(
        lat: Double,
        lon: Double,
        radius: Int? = null,
        category: String? = null,
        query: String? = null,
    ): Result<List<PlaceDto>> = apiCall {
        ApiClient.placeApi.getNearbyPlaces(lat, lon, radius, category, query)
    }

    /**
     * Creates a place through the authenticated API. The result contains the server's
     * generated ID for the next photo upload or navigation step. The shared apiCall
     * converts HTTP and connection failures into ApiError for the add-place screen.
     */
    suspend fun createPlace(request: CreatePlaceRequest): Result<CreatedPlaceDto> = apiCall {
        ApiClient.placeApi.createPlace(request)
    }

    /**
     * Upload one photo to an existing place using the same authenticated client.
     * The caller supplies the image body with its media type. Build the multipart
     * part here so the UI never needs to know the API's required field name.
     */
    suspend fun uploadPhoto(placeId: Long, fileName: String, body: RequestBody): Result<PhotoDto> = apiCall {
        val part = MultipartBody.Part.createFormData("photo", fileName, body)
        ApiClient.placeApi.uploadPhoto(placeId, part)
    }
}
