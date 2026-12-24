package com.hoodie.app.ui.explore

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import com.hoodie.app.R
import com.hoodie.app.data.remote.dto.PlaceDto
import com.hoodie.app.data.repo.AuthRepository
import com.hoodie.app.databinding.FragmentExploreMapBinding
import com.hoodie.app.ui.add.AddPlaceCategory
import com.hoodie.app.ui.add.AddPlaceNavigation
import com.hoodie.app.ui.detail.TURKISH
import com.hoodie.app.ui.detail.categoryIconRes
import com.hoodie.app.ui.detail.categoryLine
import com.hoodie.app.ui.detail.loadCover
import com.hoodie.app.ui.detail.ratingText
import com.hoodie.app.ui.map.configureHoodieMap
import com.hoodie.app.ui.map.prepareMapCache
import com.hoodie.app.util.isWidthCramped
import com.hoodie.app.util.limitContentWidth
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

/**
 * Explore screen (Person B). Shows a pannable OpenStreetMap and obtains a foreground
 * device location only after permission is granted. Searching from the map's center
 * also works when location access is unavailable. Each nearby result has its own pin:
 * tapping it shows the place in the panel below the map, and tapping the panel opens the
 * detail screen. A search bar and category chips above the map filter the results.
 * The screen also holds the entries to saved places and logging out.
 */
class ExploreMapFragment : Fragment() {

    // The map and binding belong to the view lifecycle, not the retained ViewModel.
    private var _binding: FragmentExploreMapBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ExploreMapViewModel by viewModels()
    private var userMarker: Marker? = null
    // Pins by place id, plus what they were last drawn for (see renderPlaceMarkers).
    private val placeMarkers = mutableMapOf<Long, Marker>()
    private var renderedPlaces: List<PlaceDto> = emptyList()
    private var renderedSelectionId: Long? = null
    // Filter chips by category code; the key of the "all" chip is null.
    private var filterChips: Map<String?, Chip> = emptyMap()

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
        lastCamera = MapCamera(latitude, longitude, zoom)
        adaptToScreenSize()

        // A tap on the map beside the pins closes the selected place. The overlay is added
        // first, so pins (drawn later) get the tap before it.
        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                hideKeyboard()
                viewModel.selectPlace(null)
                return false
            }

            override fun longPressHelper(point: GeoPoint): Boolean = false
        }))

        setUpFilters()
        binding.buttonLocation.setOnClickListener { onLocationClicked() }
        binding.buttonLocationSettings.setOnClickListener { onLocationClicked() }
        binding.groupSelectedPlace.setOnClickListener {
            viewModel.state.value.selectedPlaceId?.let(::openPlaceDetail)
        }
        binding.buttonSaved.setOnClickListener {
            val navController = findNavController()
            // A rapid second tap may already have left this screen.
            if (navController.currentDestination?.id == R.id.exploreMapFragment) {
                navController.navigate(R.id.action_explore_to_saved)
            }
        }
        binding.buttonMore.setOnClickListener(::showMenu)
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
                launch { viewModel.state.collect { render(it) } }
                launch { viewModel.filteredResults.collect(::moveCameraToResults) }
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
            viewModel.showNewPlace(coordinates)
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

    /**
     * Capture camera values before the MapView detaches or the Activity saves state.
     *
     * osmdroid applies setCenter only at the map's first layout and reports the center 0, 0
     * until then. If the view is destroyed that early (several configuration changes in a
     * row), the camera set in onViewCreated is kept; otherwise the map would reopen in the
     * ocean and "Mekan ekle" would suggest that point.
     */
    private fun rememberMapCamera() {
        _binding?.mapView?.takeIf { it.isLayoutOccurred }?.let { map ->
            val center = map.mapCenter
            lastCamera = MapCamera(center.latitude, center.longitude, map.zoomLevelDouble)
        }
    }

    /** Fills the row of category chips and connects them and the search bar to the ViewModel. */
    private fun setUpFilters() {
        // "All" first, then the same categories in the same order as on the add place screen.
        val categories = listOf<AddPlaceCategory?>(null) + AddPlaceCategory.entries
        filterChips = categories.associate { category ->
            val chip = layoutInflater.inflate(R.layout.item_filter_chip, binding.filterChips, false) as Chip
            chip.setText(category?.label ?: R.string.explore_filter_all)
            // The icons match the pins on the map.
            if (category != null) chip.setChipIconResource(categoryIconRes(category.apiValue))
            chip.setOnClickListener { viewModel.selectCategory(category?.apiValue) }
            binding.filterChips.addView(chip)
            category?.apiValue to chip
        }

        binding.inputSearch.doAfterTextChanged { viewModel.setQuery(it?.toString().orEmpty()) }
        binding.inputSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard()
                viewModel.submitQuery()
                true
            } else {
                false
            }
        }
        binding.buttonClearSearch.setOnClickListener { binding.inputSearch.text?.clear() }
    }

    private fun hideKeyboard() {
        binding.inputSearch.clearFocus()
        WindowCompat.getInsetsController(requireActivity().window, binding.root).hide(WindowInsetsCompat.Type.ime())
    }

    /**
     * After a filter change the only results may lie outside the visible part of the map,
     * e.g. a museum 6 km away. Then zoom out or move just enough to show all of them. The
     * camera stays where the user put it as long as at least one result is visible.
     */
    private fun moveCameraToResults(places: List<PlaceDto>) {
        val map = binding.mapView
        // Before its first layout the map has no size and no visible area to compare with.
        if (places.isEmpty() || !map.isLayoutOccurred) return
        val points = places.map { GeoPoint(it.latitude, it.longitude) }
        val visibleArea = map.boundingBox
        if (points.any(visibleArea::contains)) return
        // The border keeps pins away from the controls that lie over the map's edges.
        val border = minOf(map.width, map.height) / 4
        map.zoomToBoundingBox(BoundingBox.fromGeoPoints(points), false, border, DEFAULT_ZOOM, null)
    }

    /** Centers the panel on wide screens and makes room for large text on narrow ones. */
    private fun adaptToScreenSize() {
        binding.groupStatus.limitContentWidth()
        binding.groupSelectedPlace.limitContentWidth()
        if (requireContext().isWidthCramped()) {
            // Beside the wide add button the attribution would be broken in the middle of its
            // words. Stacked, it uses the free space beside the small location button: the
            // negative margin lets the buttons start at the height of that button.
            val locationButton = binding.buttonLocation.layoutParams
            binding.mapBottomRow.orientation = LinearLayout.VERTICAL
            binding.mapAttributionGroup.updateLayoutParams<LinearLayout.LayoutParams> {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                weight = 0f
                marginEnd += locationButton.width
                bottomMargin = -locationButton.height
            }
        }
    }

    /** Opens the three dots menu, which holds "Log out". */
    private fun showMenu(anchor: View) {
        PopupMenu(requireContext(), anchor, Gravity.END).apply {
            inflate(R.menu.menu_explore)
            setOnMenuItemClickListener { item ->
                // Only the token is deleted here; MainActivity.observeSession() then opens the
                // login screen, exactly as it does after a 401.
                if (item.itemId == R.id.action_logout) AuthRepository().logout()
                true
            }
            show()
        }
    }

    /** Keep the permission request tied to an explicit user action on the map screen. */
    private fun onLocationClicked() {
        // The panel must show the outcome of the request instead of the selected place.
        viewModel.selectPlace(null)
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
     * Replace the pins when the nearby list changes, and restyle at most two pins when only
     * the selection changes. The ViewModel clears the list while a new search is loading or
     * if it fails, so outdated pins disappear. Location-status changes and repeated state
     * emissions must not duplicate the pins.
     */
    private fun renderPlaceMarkers(places: List<PlaceDto>, selectedId: Long?) {
        if (places == renderedPlaces && selectedId == renderedSelectionId) return
        val map = binding.mapView
        if (places != renderedPlaces) {
            placeMarkers.values.forEach { marker ->
                map.overlays.remove(marker)
                marker.onDetach(map)
            }
            placeMarkers.clear()
            places.forEach { place ->
                val marker = Marker(map).apply {
                    id = place.id.toString()
                    title = place.name
                    position = GeoPoint(place.latitude, place.longitude)
                    // The panel replaces the default osmdroid information bubble.
                    setInfoWindow(null)
                    setOnMarkerClickListener { _, _ ->
                        hideKeyboard()
                        viewModel.selectPlace(place.id)
                        true
                    }
                }
                stylePin(marker, place, selected = place.id == selectedId)
                placeMarkers[place.id] = marker
                map.overlays.add(marker)
            }
        } else {
            places.filter { it.id == selectedId || it.id == renderedSelectionId }.forEach { place ->
                stylePin(placeMarkers.getValue(place.id), place, selected = place.id == selectedId)
            }
        }
        // The last overlay is drawn on top, so neighbors do not cover the selected pin.
        placeMarkers[selectedId]?.let { selected ->
            map.overlays.remove(selected)
            map.overlays.add(selected)
        }
        renderedPlaces = places
        renderedSelectionId = selectedId
        map.invalidate()
    }

    /** White circle around the place, or a larger green pin whose tip points at it. */
    private fun stylePin(marker: Marker, place: PlaceDto, selected: Boolean) {
        marker.icon = pinIcon(place.category, selected)
        marker.setAnchor(Marker.ANCHOR_CENTER, if (selected) Marker.ANCHOR_BOTTOM else Marker.ANCHOR_CENTER)
    }

    /** Draws the category icon on top of the pin background. */
    private fun pinIcon(category: String, selected: Boolean): Drawable {
        val context = requireContext()
        val background = ContextCompat.getDrawable(
            context, if (selected) R.drawable.explore_pin_selected else R.drawable.explore_pin,
        )!!
        val icon = ContextCompat.getDrawable(context, categoryIconRes(category))!!.mutate()
        icon.setTint(ContextCompat.getColor(context, if (selected) R.color.hoodie_surface else R.color.hoodie_green))
        val density = resources.displayMetrics.density
        val size = ((if (selected) 24 else 18) * density).toInt()
        return LayerDrawable(arrayOf(background, icon)).apply {
            setLayerSize(1, size, size)
            if (selected) {
                // Center the icon in the 48dp circle, not in the whole pin with its tip.
                setLayerGravity(1, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                setLayerInsetTop(1, (12 * density).toInt())
            } else {
                setLayerGravity(1, Gravity.CENTER)
            }
        }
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
        renderFilters(state)
        renderUserLocation(state.userLocation)
        renderPlaceMarkers(state.places, state.selectedPlaceId)
        renderSelectedPlace(state)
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
        // The round button has no text. When a tap opens a system settings page instead of
        // searching, the panel also offers it as a button that says so.
        val settingsLabel = when (state.locationStatus) {
            ExploreLocationStatus.LOCATION_DISABLED -> R.string.explore_button_location_settings
            ExploreLocationStatus.PERMISSION_SETTINGS_REQUIRED -> R.string.explore_button_permission_settings
            else -> null
        }
        binding.buttonLocation.contentDescription = getString(settingsLabel ?: R.string.explore_button_location)
        binding.buttonLocationSettings.isVisible = settingsLabel != null
        settingsLabel?.let(binding.buttonLocationSettings::setText)
        binding.placesProgress.visibility = if (state.isLoading) View.VISIBLE else View.INVISIBLE
        binding.buttonSearchArea.isEnabled = !state.isLoading
        binding.textPlacesStatus.text = when {
            state.isLoading -> getString(R.string.explore_places_loading)
            state.placesError != null -> getString(state.placesError)
            state.places.isEmpty() -> emptyMessage(state)
            state.searchText.isNotEmpty() -> resources.getQuantityString(
                R.plurals.explore_search_count, state.places.size, state.places.size, state.searchText,
            )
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

    private fun renderFilters(state: ExploreUiState) {
        // The ViewModel changes the text itself only when it resets the filters. Setting an
        // equal text again would move the cursor while the user is typing.
        if (binding.inputSearch.text?.toString() != state.query) binding.inputSearch.setText(state.query)
        binding.buttonClearSearch.isVisible = state.query.isNotEmpty()
        filterChips[state.category]?.isChecked = true
    }

    /** Nothing was found: the advice depends on which filters are active. */
    private fun emptyMessage(state: ExploreUiState): String = when {
        state.searchText.isNotEmpty() -> getString(
            if (state.category != null) R.string.explore_search_empty_category else R.string.explore_search_empty,
            state.searchText,
        )
        state.category != null -> getString(R.string.explore_places_empty_category)
        else -> getString(R.string.explore_places_empty)
    }

    /** The panel shows either the selected place or the status texts. */
    private fun renderSelectedPlace(state: ExploreUiState) {
        val place = state.selectedPlace
        binding.groupStatus.isVisible = place == null
        binding.groupSelectedPlace.isVisible = place != null
        if (place == null) return
        binding.imageSelectedCover.loadCover(place.coverPhotoUrl, place.category)
        binding.textSelectedName.text = place.name
        binding.textSelectedCategory.text =
            categoryLine(requireContext(), place.category, place.startsAt, place.endsAt)
        binding.textSelectedRating.text =
            ratingText(requireContext(), place.averageRating, place.reviewCount, R.string.place_rating_format)
        val distance = place.distanceMeters.takeIf { state.distancesAreFromUser }
        binding.textSelectedDistance.isVisible = distance != null
        binding.textSelectedDistance.text = distance?.let(::formatDistance)
    }

    /** "350 m" below one kilometer, "1,2 km" above. */
    private fun formatDistance(meters: Int): String =
        if (meters < 1000) getString(R.string.explore_distance_meters, meters)
        else getString(R.string.explore_distance_kilometers, String.format(TURKISH, "%.1f", meters / 1000.0))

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
        renderedSelectionId = null
        filterChips = emptyMap()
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
