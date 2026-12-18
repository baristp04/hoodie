package com.hoodie.app.ui.explore

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.hoodie.app.R
import com.hoodie.app.data.remote.dto.PlaceDto
import com.hoodie.app.databinding.FragmentExploreMapBinding
import com.hoodie.app.ui.add.AddPlaceNavigation
import com.hoodie.app.ui.map.configureHoodieMap
import com.hoodie.app.ui.map.prepareMapCache
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker

/**
 * Explore screen (Person B). Shows a pannable OpenStreetMap and obtains a foreground
 * device location only after permission is granted. Searching from the map's center
 * also works when location access is unavailable. Each nearby result has its own
 * interactive place marker that opens the detail screen with the selected place ID.
 */
class ExploreMapFragment : Fragment() {

    // The map and binding belong to the view lifecycle, not the retained ViewModel.
    private var _binding: FragmentExploreMapBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ExploreMapViewModel by viewModels()
    private var userMarker: Marker? = null
    private val placeMarkers = mutableListOf<Marker>()
    private var renderedPlaces: List<PlaceDto> = emptyList()

    // Keep the last visible camera when the map's view is destroyed on navigation.
    // A return from place details should preserve the zoom and the panned area.
    private data class MapCamera(val latitude: Double, val longitude: Double, val zoom: Double)
    private var lastCamera: MapCamera? = null

    // Each provider receives its own cancellation signal. A single signal cannot
    // safely hold several providers' cancellation listeners at the same time.
    private class LocationAttempt(val signals: List<CancellationSignal>, var remaining: Int)
    private var locationAttempt: LocationAttempt? = null
    private var locationTimeout: Job? = null

    // Request fine and coarse together: Android 12+ can grant approximate location
    // instead of precise access. Either permission is sufficient to search nearby.
    private val locationPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasLocationPermission()) requestUserLocation()
        else recordPermissionMissing(denied = true)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        prepareMapCache(requireContext())
        _binding = FragmentExploreMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val map = binding.mapView
        map.configureHoodieMap()

        // Restore the visible camera after rotation or returning from details, even if
        // the user panned away from the last searched location.
        val center = viewModel.state.value.searchCenter
        val previousCamera = lastCamera ?: MapCamera(center.latitude, center.longitude, DEFAULT_ZOOM)
        val latitude = savedInstanceState?.getDouble(MAP_LATITUDE, previousCamera.latitude) ?: previousCamera.latitude
        val longitude = savedInstanceState?.getDouble(MAP_LONGITUDE, previousCamera.longitude) ?: previousCamera.longitude
        val zoom = savedInstanceState?.getDouble(MAP_ZOOM, previousCamera.zoom) ?: previousCamera.zoom
        map.controller.setZoom(zoom)
        map.controller.setCenter(GeoPoint(latitude, longitude))

        binding.buttonLocation.setOnClickListener { onLocationClicked() }
        binding.buttonAddPlace.setOnClickListener {
            val navController = findNavController()
            if (navController.currentDestination?.id == R.id.exploreMapFragment) {
                val mapCenter = binding.mapView.mapCenter
                val center = ExploreCoordinates(mapCenter.latitude, mapCenter.longitude)
                navController.navigate(
                    R.id.action_explore_to_add,
                    AddPlaceNavigation.arguments(center, viewModel.state.value.userLocation),
                )
            }
        }
        binding.buttonSearchArea.setOnClickListener {
            val mapCenter = binding.mapView.mapCenter
            viewModel.searchNearby(ExploreCoordinates(mapCenter.latitude, mapCenter.longitude))
        }
        binding.mapAttribution.setOnClickListener {
            openSettingsOrLink(Intent(Intent.ACTION_VIEW, "https://www.openstreetmap.org/copyright".toUri()))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val state = viewModel.state.value
        // On returning from Add Place, search the newly saved location before any
        // automatic location refresh can move the camera away from its marker.
        val result = findNavController().getBackStackEntry(R.id.exploreMapFragment).savedStateHandle
            .remove<Bundle>(AddPlaceNavigation.RESULT)
        if (result != null) {
            if (!hasLocationPermission()) recordPermissionMissing()
            else if (state.locationStatus == ExploreLocationStatus.LOCATING) viewModel.locationUnavailable()
            val coordinates = ExploreCoordinates(result.getDouble(AddPlaceNavigation.LATITUDE), result.getDouble(AddPlaceNavigation.LONGITUDE))
            centerOn(coordinates)
            viewModel.searchNearby(coordinates)
            return
        }
        if (hasLocationPermission()) {
            // Already granted on a previous visit, or granted through system settings.
            // Reuse a successful fix through rotation; restart a cancelled/pending fix.
            val manager = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
            if (state.userLocation == null || state.locationStatus != ExploreLocationStatus.LOCATED ||
                !LocationManagerCompat.isLocationEnabled(manager) || state.isPreciseLocation != hasPrecisePermission()
            ) {
                requestUserLocation()
            }
        } else {
            recordPermissionMissing()
            if (state.userLocation != null && state.searchCenter == state.userLocation) {
                centerOn(DEFAULT_EXPLORE_CENTER)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        binding.mapView.onPause()
        super.onPause()
    }

    override fun onStop() {
        // The location request is foreground-only. The next onStart can resume it if
        // the permission is still granted; no provider callback can update a stopped view.
        cancelLocationRequest()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        rememberMapCamera()
        lastCamera?.let { camera ->
            outState.putDouble(MAP_LATITUDE, camera.latitude)
            outState.putDouble(MAP_LONGITUDE, camera.longitude)
            outState.putDouble(MAP_ZOOM, camera.zoom)
        }
        super.onSaveInstanceState(outState)
    }

    /** Capture camera values before the MapView detaches or the Activity saves state. */
    private fun rememberMapCamera() {
        _binding?.mapView?.let { map ->
            val center = map.mapCenter
            lastCamera = MapCamera(center.latitude, center.longitude, map.zoomLevelDouble)
        }
    }

    /** Keep the permission request tied to an explicit user action on the map screen. */
    private fun onLocationClicked() {
        when {
            hasLocationPermission() -> {
                if (viewModel.state.value.locationStatus == ExploreLocationStatus.LOCATION_DISABLED) {
                    openSettingsOrLink(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                } else {
                    requestUserLocation()
                }
            }
            viewModel.state.value.locationStatus == ExploreLocationStatus.PERMISSION_SETTINGS_REQUIRED -> openSettingsOrLink(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${requireContext().packageName}".toUri()),
            )
            else -> locationPermissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    private fun hasPrecisePermission(): Boolean =
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun hasLocationPermission(): Boolean = hasPrecisePermission() ||
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * After a denial, determine whether Android can show another permission prompt.
     * Save that distinction in the ViewModel, so rendering reacts to a second denial.
     * A fresh install has no rationale either, but can request permission for the first time.
     */
    private fun recordPermissionMissing(denied: Boolean = false) {
        val previous = viewModel.state.value.locationStatus
        val hadDenial = denied || previous == ExploreLocationStatus.PERMISSION_DENIED ||
            previous == ExploreLocationStatus.PERMISSION_SETTINGS_REQUIRED
        val settingsRequired = hadDenial &&
            !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) &&
            !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)
        viewModel.locationPermissionMissing(hadDenial, settingsRequired)
    }

    /**
     * Obtain one fresh location rather than continuously tracking the user. AndroidX
     * bridges the platform's current-location API to older supported Android versions.
     * Try enabled fused, GPS (precise only), and network providers together so devices
     * without Play Services or with only approximate access can still return a fix.
     */
    @SuppressLint("MissingPermission")
    private fun requestUserLocation() {
        if (_binding == null || locationAttempt != null) return
        if (!hasLocationPermission()) {
            recordPermissionMissing()
            return
        }
        val manager = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!LocationManagerCompat.isLocationEnabled(manager)) {
            viewModel.locationUnavailable(disabled = true)
            return
        }

        val precise = hasPrecisePermission()
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            if (precise) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { it in manager.getProviders(true) }
        if (providers.isEmpty()) {
            viewModel.locationUnavailable()
            return
        }

        viewModel.locationStarted()
        val attempt = LocationAttempt(providers.map { CancellationSignal() }, providers.size)
        locationAttempt = attempt
        locationTimeout = viewLifecycleOwner.lifecycleScope.launch {
            delay(LOCATION_TIMEOUT_MILLIS)
            if (locationAttempt === attempt) {
                cancelLocationRequest()
                viewModel.locationUnavailable()
            }
        }

        val executor = ContextCompat.getMainExecutor(requireContext())
        providers.zip(attempt.signals).forEach { (provider, signal) ->
            try {
                LocationManagerCompat.getCurrentLocation(manager, provider, signal, executor) { location ->
                    onLocationResult(attempt, location)
                }
            } catch (_: SecurityException) {
                // Permission may change while a provider request is being registered.
                onLocationResult(attempt, null)
            } catch (_: IllegalArgumentException) {
                // A provider can disappear between listing it and asking for a fix.
                onLocationResult(attempt, null)
            }
        }
    }

    /** Only the first successful provider may move the camera and start a nearby search. */
    private fun onLocationResult(attempt: LocationAttempt, location: Location?) {
        if (locationAttempt !== attempt || _binding == null) return
        if (!hasLocationPermission()) {
            cancelLocationRequest()
            recordPermissionMissing(denied = true)
        } else if (location != null) {
            cancelLocationRequest()
            val coordinates = ExploreCoordinates(location.latitude, location.longitude)
            viewModel.locationFound(coordinates, hasPrecisePermission())
            centerOn(coordinates)
        } else if (--attempt.remaining == 0) {
            cancelLocationRequest()
            viewModel.locationUnavailable()
        }
    }

    private fun cancelLocationRequest() {
        val attempt = locationAttempt
        locationAttempt = null
        attempt?.signals?.forEach(CancellationSignal::cancel)
        locationTimeout?.cancel()
        locationTimeout = null
    }

    private fun centerOn(coordinates: ExploreCoordinates) {
        binding.mapView.controller.setZoom(DEFAULT_ZOOM)
        binding.mapView.controller.setCenter(GeoPoint(coordinates.latitude, coordinates.longitude))
    }

    /** Paint the device position separately, below the interactive place markers. */
    private fun renderUserLocation(location: ExploreCoordinates?) {
        val map = binding.mapView
        if (location == null) {
            userMarker?.let { marker ->
                map.overlays.remove(marker)
                marker.onDetach(map)
            }
            userMarker = null
        } else {
            val marker = userMarker ?: Marker(map).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = ContextCompat.getDrawable(requireContext(), R.drawable.explore_user_location)
                title = getString(R.string.explore_location_marker)
                // Place pins draw and receive taps above the blue user location dot.
                map.overlays.add(0, this)
                userMarker = this
            }
            marker.position = GeoPoint(location.latitude, location.longitude)
        }
        map.invalidate()
    }

    /**
     * Replace just the result markers when the nearby list changes. The ViewModel clears
     * the list while a new search is loading or if it fails, so outdated pins disappear.
     * Location-status changes and repeated state emissions must not duplicate the pins.
     */
    private fun renderPlaceMarkers(places: List<PlaceDto>) {
        if (places == renderedPlaces) return
        val map = binding.mapView
        placeMarkers.forEach { marker ->
            map.overlays.remove(marker)
            marker.onDetach(map)
        }
        placeMarkers.clear()

        places.forEach { place ->
            val marker = Marker(map).apply {
                id = place.id.toString()
                title = place.name
                position = GeoPoint(place.latitude, place.longitude)
                icon = ContextCompat.getDrawable(requireContext(), R.drawable.explore_place_marker)
                // The pin's tip lies on the place coordinates. Tapping it opens details
                // directly, without the default osmdroid information bubble.
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                setInfoWindow(null)
                setOnMarkerClickListener { _, _ ->
                    openPlaceDetail(place.id)
                    true
                }
            }
            placeMarkers.add(marker)
            map.overlays.add(marker)
        }
        renderedPlaces = places
        map.invalidate()
    }

    /** Pass the database's Long ID via Role A's existing navigation graph to Role C. */
    private fun openPlaceDetail(placeId: Long) {
        if (_binding == null || !viewLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val navController = findNavController()
        // A rapid second tap or a session change may already have left Explore.
        if (navController.currentDestination?.id == R.id.exploreMapFragment) {
            val arguments = Bundle().apply { putLong("placeId", placeId) }
            navController.navigate(R.id.action_explore_to_detail, arguments)
        }
    }

    private fun render(state: ExploreUiState) {
        renderUserLocation(state.userLocation)
        renderPlaceMarkers(state.places)
        val locationMessage = when (state.locationStatus) {
            ExploreLocationStatus.PERMISSION_REQUIRED -> R.string.explore_location_permission_required
            ExploreLocationStatus.PERMISSION_DENIED,
            ExploreLocationStatus.PERMISSION_SETTINGS_REQUIRED -> R.string.explore_location_permission_denied
            ExploreLocationStatus.LOCATING -> R.string.explore_location_locating
            ExploreLocationStatus.LOCATION_DISABLED -> R.string.explore_location_disabled
            ExploreLocationStatus.UNAVAILABLE -> R.string.explore_location_unavailable
            ExploreLocationStatus.LOCATED -> if (state.isPreciseLocation) R.string.explore_location_found else R.string.explore_location_approximate
        }
        binding.textLocationStatus.setText(locationMessage)
        binding.buttonLocation.isEnabled = state.locationStatus != ExploreLocationStatus.LOCATING
        binding.buttonLocation.setText(when {
            state.locationStatus == ExploreLocationStatus.LOCATION_DISABLED -> R.string.explore_button_location_settings
            state.locationStatus == ExploreLocationStatus.PERMISSION_SETTINGS_REQUIRED -> R.string.explore_button_permission_settings
            else -> R.string.explore_button_location
        })
        binding.placesProgress.visibility = if (state.isLoading) View.VISIBLE else View.INVISIBLE
        binding.buttonSearchArea.isEnabled = !state.isLoading
        binding.textPlacesStatus.text = when {
            state.isLoading -> getString(R.string.explore_places_loading)
            state.placesError != null -> getString(state.placesError)
            state.places.isEmpty() -> getString(R.string.explore_places_empty)
            else -> resources.getQuantityString(R.plurals.explore_places_count, state.places.size, state.places.size)
        }
        binding.textPlacesStatus.setTextColor(
            if (state.placesError != null) MaterialColors.getColor(
                binding.textPlacesStatus, androidx.appcompat.R.attr.colorError,
            ) else MaterialColors.getColor(
                binding.textPlacesStatus, com.google.android.material.R.attr.colorOnSurface,
            ),
        )
    }

    /** Devices without a browser, including a plain AOSP emulator, can still display the map. */
    private fun openSettingsOrLink(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(requireContext(), R.string.explore_error_no_browser, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        cancelLocationRequest()
        rememberMapCamera()
        binding.mapView.onDetach()
        userMarker = null
        // onDetach disposes the overlays; a recreated view must build them again.
        placeMarkers.clear()
        renderedPlaces = emptyList()
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val DEFAULT_ZOOM = 14.0
        private const val LOCATION_TIMEOUT_MILLIS = 20_000L
        private const val MAP_LATITUDE = "explore_map_latitude"
        private const val MAP_LONGITUDE = "explore_map_longitude"
        private const val MAP_ZOOM = "explore_map_zoom"
    }
}
