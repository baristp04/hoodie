package com.hoodie.app.ui.add

import android.os.Bundle
import com.hoodie.app.R
import com.hoodie.app.ui.explore.ExploreCoordinates

/** Arguments and the result exchanged through the Explore -> Add and Saved -> Edit actions. */
internal object AddPlaceNavigation {
    const val LATITUDE = "addLatitude"
    const val LONGITUDE = "addLongitude"
    const val USER_LATITUDE = "addUserLatitude"
    const val USER_LONGITUDE = "addUserLongitude"
    const val RESULT = "addPlaceResult"
    const val PLACE_ID = "addPlaceId"
    const val EDIT_PLACE_ID = "editPlaceId"

    /** Title of the toolbar; nav_graph.xml declares it with "Mekan Ekle" as the default. */
    private const val TITLE = "titleRes"

    /** Opens the form with an existing place. */
    fun editArguments(placeId: Long): Bundle = Bundle().apply {
        putLong(EDIT_PLACE_ID, placeId)
        putInt(TITLE, R.string.title_edit_place)
    }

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
