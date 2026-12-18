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
import com.hoodie.app.R
import com.hoodie.app.databinding.FragmentExploreMapBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.Marker
import java.io.File

/**
 * Explore screen (Person B). Shows a pannable OpenStreetMap and obtains a foreground
 * device location only after permission is granted. Searching from the map's center
 * also works when location access is unavailable. Place markers and navigation to
 * the detail screen will build on the nearby results in Phase 2.
 */
class ExploreMapFragment : Fragment() {

    // The map and binding belong to the view lifecycle, not the retained ViewModel.
    private var _binding: FragmentExploreMapBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ExploreMapViewModel by viewModels()
    private var userMarker: Marker? = null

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
        // Set up an app-private, persistent tile cache before MapView creates its tile
        // provider. No shared storage permission is needed on any supported Android version.
        val basePath = File(requireContext().filesDir, "osmdroid")
        val tileCache = File(basePath, "tiles").apply { mkdirs() }
        Configuration.getInstance().apply {
            osmdroidBasePath = basePath
            osmdroidTileCache = tileCache
        }
        _binding = FragmentExploreMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val map = binding.mapView
        // Use the HTTPS OSM tile endpoint. HoodieApp already supplies the app User-Agent;
        // tiles use osmdroid's normal HTTP-aware caching and the visible license link below.
        map.setTileSource(
            XYTileSource("Mapnik", 0, 19, 256, ".png", arrayOf("https://tile.openstreetmap.org/")),
        )
        map.setMultiTouchControls(true)
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)

        // Restore the visible camera after rotation, even if the user panned away from
        // the last searched location. A new view otherwise starts at that search center.
        val center = viewModel.state.value.searchCenter
        val latitude = savedInstanceState?.getDouble(MAP_LATITUDE, center.latitude) ?: center.latitude
        val longitude = savedInstanceState?.getDouble(MAP_LONGITUDE, center.longitude) ?: center.longitude
        val zoom = savedInstanceState?.getDouble(MAP_ZOOM, DEFAULT_ZOOM) ?: DEFAULT_ZOOM
        map.controller.setZoom(zoom)
        map.controller.setCenter(GeoPoint(latitude, longitude))

        binding.buttonLocation.setOnClickListener { onLocationClicked() }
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
        if (hasLocationPermission()) {
            // Already granted on a previous visit, or granted through system settings.
            // Reuse a successful fix through rotation; restart a cancelled/pending fix.
            if (state.userLocation == null || state.locationStatus != ExploreLocationStatus.LOCATED) {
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
        _binding?.mapView?.let { map ->
            outState.putDouble(MAP_LATITUDE, map.mapCenter.latitude)
            outState.putDouble(MAP_LONGITUDE, map.mapCenter.longitude)
            outState.putDouble(MAP_ZOOM, map.zoomLevelDouble)
        }
        super.onSaveInstanceState(outState)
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

    /** Paint a single device-position marker. Place result markers are a later feature. */
    private fun renderUserLocation(location: ExploreCoordinates?) {
        val map = binding.mapView
        if (location == null) {
            userMarker?.let { map.overlays.remove(it) }
            userMarker = null
        } else {
            val marker = userMarker ?: Marker(map).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = ContextCompat.getDrawable(requireContext(), R.drawable.explore_user_location)
                title = getString(R.string.explore_location_marker)
                map.overlays.add(this)
                userMarker = this
            }
            marker.position = GeoPoint(location.latitude, location.longitude)
        }
        map.invalidate()
    }

    private fun render(state: ExploreUiState) {
        renderUserLocation(state.userLocation)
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
            else -> resources.getQuantityString(R.plurals.explore_places_count, state.places.size, state.places.size)
        }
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
        binding.mapView.onDetach()
        userMarker = null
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
