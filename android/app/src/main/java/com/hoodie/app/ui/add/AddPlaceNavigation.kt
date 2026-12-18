package com.hoodie.app.ui.add

import android.os.Bundle
import com.hoodie.app.ui.explore.ExploreCoordinates

/** Arguments and the result exchanged through the existing Explore -> Add action. */
internal object AddPlaceNavigation {
    const val LATITUDE = "addLatitude"
    const val LONGITUDE = "addLongitude"
    const val USER_LATITUDE = "addUserLatitude"
    const val USER_LONGITUDE = "addUserLongitude"
    const val RESULT = "addPlaceResult"
    const val PLACE_ID = "addPlaceId"

    fun arguments(center: ExploreCoordinates, userLocation: ExploreCoordinates?): Bundle = Bundle().apply {
        putDouble(LATITUDE, center.latitude)
        putDouble(LONGITUDE, center.longitude)
        userLocation?.let {
            putDouble(USER_LATITUDE, it.latitude)
            putDouble(USER_LONGITUDE, it.longitude)
        }
    }

    fun result(placeId: Long, coordinates: ExploreCoordinates): Bundle = Bundle().apply {
        putLong(PLACE_ID, placeId)
        putDouble(LATITUDE, coordinates.latitude)
        putDouble(LONGITUDE, coordinates.longitude)
    }
}
