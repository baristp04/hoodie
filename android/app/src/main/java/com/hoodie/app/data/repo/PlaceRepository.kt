package com.hoodie.app.data.repo

import com.hoodie.app.data.remote.ApiClient
import com.hoodie.app.data.remote.apiCall
import com.hoodie.app.data.remote.dto.PlaceDto

/**
 * Listing, detail, creating places, uploading photos and posting reviews.
 * Owners: Person B (list, create, photos) and Person C (detail, reviews, added after B's first push).
 *
 * The repository layer hides from the ViewModels where the data comes from
 * (network or local database), so screens only ask for results.
 *
 * TODO: Add place creation, photo upload, place detail and review calls as those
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
}
