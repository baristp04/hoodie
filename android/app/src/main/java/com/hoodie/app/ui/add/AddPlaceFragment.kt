package com.hoodie.app.ui.add

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import coil3.load
import coil3.request.Disposable
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.hoodie.app.R
import com.hoodie.app.databinding.FragmentAddPlaceBinding
import com.hoodie.app.ui.detail.TURKISH
import com.hoodie.app.ui.explore.ExploreCoordinates
import com.hoodie.app.ui.map.configureHoodieMap
import com.hoodie.app.ui.map.prepareMapCache
import com.hoodie.app.util.limitContentWidth
import com.hoodie.app.util.showError
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Add place screen (Person B). The user chooses the category, location and optional
 * photo. The retained ViewModel validates fields and manages the two API calls;
 * this fragment renders state, handles the document, date and time pickers and controls the map.
 * The saved places screen opens the same form to change a place the user has added.
 */
class AddPlaceFragment : Fragment() {

    // Keep view-specific map and preview resources only for the view lifecycle.
    private var _binding: FragmentAddPlaceBinding? = null
    private val binding get() = _binding!!
    private val viewModel: AddPlaceViewModel by viewModels()
    private var locationMarker: Marker? = null
    private var renderedPhoto: AddPlacePhoto? = null
    private var photoRequest: Disposable? = null
    private var categoryChips: Map<AddPlaceCategory, Chip> = emptyMap()
    private var scheduleButtons: Map<ScheduleField, MaterialButton> = emptyMap()
    private var rendering = false
    // An edited place is loaded after the map was created, so the map has to move to it once.
    private var centerOnLoadedPlace = false
    private var reportedPlaceId: Long? = null
    private var lastErrorTarget: Int? = null
    private var lastSaveError: Int? = null

    // The system document picker grants access only to the explicitly chosen file,
    // so this screen needs no broad storage or gallery permissions.
    private val photoPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::selectPhoto)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        prepareMapCache(requireContext())
        _binding = FragmentAddPlaceBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.addColumn.limitContentWidth()
        binding.addFooter.limitContentWidth()
        configureLocationMap(savedInstanceState)
        // One chip per category, in the order of the enum. The ChipGroup allows one selection.
        categoryChips = AddPlaceCategory.entries.associateWith { category ->
            val chip = layoutInflater.inflate(R.layout.item_category_chip, binding.categoryChips, false) as Chip
            chip.setText(category.label)
            chip.setOnClickListener { viewModel.selectCategory(category) }
            binding.categoryChips.addView(chip)
            chip
        }
        setUpSchedule()
        centerOnLoadedPlace = viewModel.state.value.isLoading || viewModel.state.value.loadFailed
        binding.buttonUseCurrentLocation.setOnClickListener {
            viewModel.state.value.userLocation?.let { location ->
                viewModel.selectLocation(location)
                binding.locationMap.controller.setCenter(GeoPoint(location.latitude, location.longitude))
            }
        }
        binding.buttonChoosePhoto.setOnClickListener { openPhotoPicker() }
        binding.buttonChangePhoto.setOnClickListener { openPhotoPicker() }
        binding.buttonRemovePhoto.setOnClickListener { viewModel.removePhoto() }
        binding.buttonSubmitPlace.setOnClickListener {
            WindowCompat.getInsetsController(requireActivity().window, binding.root).hide(WindowInsetsCompat.Type.ime())
            viewModel.submit()
            // Identical validation results do not emit a new StateFlow value. A repeated
            // submit must still bring the invalid field back into view.
            scrollToValidationError(viewModel.state.value)
        }
        binding.buttonFinishWithoutPhoto.setOnClickListener { viewModel.finishWithoutPhoto() }

        // Collect only while resumed so a completed save never pops a destination
        // while the Activity's state is saved (for example during the document picker).
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.state.collect { render(it) }
            }
        }
    }

    /** Connects the date and time buttons, and pickers that were open before a rotation. */
    private fun setUpSchedule() {
        scheduleButtons = mapOf(
            ScheduleField.OPENS to binding.buttonOpens,
            ScheduleField.CLOSES to binding.buttonCloses,
            ScheduleField.START_DATE to binding.buttonStartDate,
            ScheduleField.START_TIME to binding.buttonStartTime,
            ScheduleField.END_DATE to binding.buttonEndDate,
            ScheduleField.END_TIME to binding.buttonEndTime,
        )
        scheduleButtons.forEach { (field, button) ->
            button.setOnClickListener { showPicker(field) }
            // Android restores an open picker by itself, but not its listener.
            childFragmentManager.findFragmentByTag(field.name)?.let { listenToPicker(field, it) }
        }
        binding.buttonClearHours.setOnClickListener {
            viewModel.setSchedule(ScheduleField.OPENS, null)
            viewModel.setSchedule(ScheduleField.CLOSES, null)
        }
        binding.buttonClearEnd.setOnClickListener {
            viewModel.setSchedule(ScheduleField.END_DATE, null)
            viewModel.setSchedule(ScheduleField.END_TIME, null)
        }
    }

    private fun showPicker(field: ScheduleField) {
        if (childFragmentManager.findFragmentByTag(field.name) != null) return
        val values = viewModel.state.value.schedule
        val picker = if (field.isDate) {
            // An end date is usually on or shortly after the start date.
            val date = values[field] ?: values[ScheduleField.START_DATE]
            MaterialDatePicker.Builder.datePicker()
                .setTitleText(field.label)
                .setSelection(date?.let { pickerDateFormat().parse(it)?.time } ?: MaterialDatePicker.todayInUtcMilliseconds())
                .build()
        } else {
            val (hour, minute) = (values[field] ?: "12:00").split(":").map(String::toInt)
            MaterialTimePicker.Builder()
                .setTitleText(field.label)
                .setTimeFormat(TimeFormat.CLOCK_24H)
                .setHour(hour)
                .setMinute(minute)
                .build()
        }
        listenToPicker(field, picker)
        picker.show(childFragmentManager, field.name)
    }

    private fun listenToPicker(field: ScheduleField, picker: Fragment) {
        when (picker) {
            is MaterialDatePicker<*> -> picker.addOnPositiveButtonClickListener {
                viewModel.setSchedule(field, pickerDateFormat().format(Date(picker.selection as Long)))
            }
            is MaterialTimePicker -> picker.addOnPositiveButtonClickListener {
                viewModel.setSchedule(field, String.format(Locale.US, "%02d:%02d", picker.hour, picker.minute))
            }
        }
    }

    /** The date picker works with midnight in UTC, whatever the time zone of the phone is. */
    private fun pickerDateFormat() =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    private fun openPhotoPicker() {
        try {
            photoPicker.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(requireContext(), R.string.add_error_photo_read, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        // Android restores the EditTexts before these listeners are installed; the
        // saved draft in the ViewModel remains the source of truth across rotation.
        listOf(binding.inputName, binding.inputDescription, binding.inputAddress).forEach { field ->
            field.doAfterTextChanged {
                if (!rendering) {
                    viewModel.updateText(
                        binding.inputName.text?.toString().orEmpty(),
                        binding.inputDescription.text?.toString().orEmpty(),
                        binding.inputAddress.text?.toString().orEmpty(),
                    )
                }
            }
        }
    }

    /** The embedded map chooses one place coordinate while retaining normal pan and zoom. */
    @SuppressLint("ClickableViewAccessibility")
    private fun configureLocationMap(savedInstanceState: Bundle?) {
        val map = binding.locationMap
        map.configureHoodieMap()
        val location = viewModel.state.value.location
        map.controller.setZoom(savedInstanceState?.getDouble(MAP_ZOOM, DEFAULT_ZOOM) ?: DEFAULT_ZOOM)
        map.controller.setCenter(GeoPoint(
            savedInstanceState?.getDouble(MAP_LATITUDE, location.latitude) ?: location.latitude,
            savedInstanceState?.getDouble(MAP_LONGITUDE, location.longitude) ?: location.longitude,
        ))

        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                viewModel.selectLocation(ExploreCoordinates(point.latitude, point.longitude))
                return true
            }

            override fun longPressHelper(point: GeoPoint): Boolean = false
        }))
        locationMarker = Marker(map).apply {
            position = GeoPoint(location.latitude, location.longitude)
            icon = ContextCompat.getDrawable(requireContext(), R.drawable.add_location_pin)
            title = getString(R.string.add_location_pin)
            setAnchor(Marker.ANCHOR_CENTER, PIN_TIP)
            setInfoWindow(null)
            setOnMarkerClickListener { _, _ -> true }
            map.overlays.add(this)
        }

        // Let touches on the map pan/zoom the map instead of scrolling the form.
        // Returning false delegates the actual gesture and tap to osmdroid.
        map.setOnTouchListener { view, event ->
            if (!viewModel.state.value.canEditDetails) true
            else {
                val active = event.actionMasked != MotionEvent.ACTION_UP && event.actionMasked != MotionEvent.ACTION_CANCEL
                view.parent.requestDisallowInterceptTouchEvent(active)
                false
            }
        }
        binding.locationMapAttribution.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, "https://www.openstreetmap.org/copyright".toUri()))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(requireContext(), R.string.explore_error_no_browser, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun render(state: AddPlaceUiState) {
        val navController = findNavController()
        // Publish the confirmed place as soon as it exists, even if the user later
        // leaves following a photo error. Explore consumes this result on return.
        // A changed place is reported to every screen by PlaceRepository.changes instead.
        state.createdPlaceId?.let { id ->
            if (reportedPlaceId != id && !state.isEditing) {
                navController.previousBackStackEntry?.savedStateHandle?.set(
                    AddPlaceNavigation.RESULT, AddPlaceNavigation.result(id, state.location),
                )
                reportedPlaceId = id
            }
        }
        if (state.stage == AddPlaceStage.COMPLETE) {
            if (navController.currentDestination?.id == R.id.addPlaceFragment) {
                Toast.makeText(requireContext(), if (state.isEditing) R.string.add_edit_success else R.string.add_success, Toast.LENGTH_SHORT).show()
                navController.popBackStack()
            }
            return
        }

        // Programmatic rendering must not be mistaken for a user's edits.
        rendering = true
        try {
            if (binding.inputName.text?.toString() != state.name) binding.inputName.setText(state.name)
            if (binding.inputDescription.text?.toString() != state.description) binding.inputDescription.setText(state.description)
            if (binding.inputAddress.text?.toString() != state.address) binding.inputAddress.setText(state.address)
        } finally {
            rendering = false
        }

        binding.layoutName.showError(state.nameError)
        categoryChips.forEach { (category, chip) ->
            chip.isChecked = category == state.category
            chip.isEnabled = state.canEditDetails
        }
        binding.textCategoryError.isVisible = state.categoryError != null
        state.categoryError?.let(binding.textCategoryError::setText)
        renderSchedule(state)
        binding.layoutAddress.showError(state.addressError)
        binding.textSavedPlace.isVisible = state.createdPlaceId != null && !state.isSaving
        listOf(binding.layoutName, binding.layoutDescription, binding.layoutAddress)
            .forEach { it.isEnabled = state.canEditDetails }
        binding.textLocationHint.isVisible = state.canEditDetails
        binding.buttonUseCurrentLocation.isVisible = state.canEditDetails && state.userLocation != null && hasLocationPermission()
        binding.textSelectedLocation.text = getString(R.string.add_location_selected, state.location.latitude, state.location.longitude)
        locationMarker?.position = GeoPoint(state.location.latitude, state.location.longitude)
        if (centerOnLoadedPlace && !state.isLoading && !state.loadFailed) {
            binding.locationMap.controller.setCenter(GeoPoint(state.location.latitude, state.location.longitude))
            centerOnLoadedPlace = false
        }
        binding.locationMap.invalidate()

        renderPhoto(state)
        val status = when {
            state.isLoading -> R.string.detail_loading
            state.isReadingPhoto -> R.string.add_status_reading_photo
            state.stage == AddPlaceStage.CREATING -> R.string.add_status_creating
            state.stage == AddPlaceStage.UPLOADING -> R.string.add_status_uploading
            else -> null
        }
        binding.textSaveStatus.isVisible = status != null
        status?.let(binding.textSaveStatus::setText)
        binding.saveProgress.isVisible = status != null
        binding.textSaveError.isVisible = state.saveError != null
        state.saveError?.let(binding.textSaveError::setText)

        val partiallySaved = state.createdPlaceId != null
        binding.buttonSubmitPlace.setText(
            when {
                state.loadFailed -> R.string.detail_button_retry
                partiallySaved -> R.string.add_button_retry_photo
                state.isEditing -> R.string.add_button_save_changes
                else -> R.string.add_button_save
            },
        )
        binding.buttonSubmitPlace.isEnabled =
            state.loadFailed || (state.canEditPhoto && (!partiallySaved || state.photo != null))
        binding.buttonFinishWithoutPhoto.isVisible = partiallySaved && !state.isSaving
        binding.buttonFinishWithoutPhoto.isEnabled = state.canEditPhoto

        // The error itself is in the fixed footer. After a failed upload, also bring the
        // photo controls at the end of the form into view, since another photo may help.
        if (state.saveError != null && state.saveError != lastSaveError && partiallySaved) {
            val scroll = binding.addScroll
            scroll.post { scroll.smoothScrollTo(0, scroll.getChildAt(0).height) }
        }
        lastSaveError = state.saveError

        // A submit can happen below the invalid text fields. Bring the first error
        // into view once, without jumping to it on every state update.
        val errorTarget = when {
            state.nameError != null -> R.id.layout_name
            state.categoryError != null -> R.id.category_chips
            state.scheduleError != null -> R.id.group_schedule
            state.addressError != null -> R.id.layout_address
            else -> null
        }
        if (errorTarget != null && errorTarget != lastErrorTarget) scrollToValidationError(state)
        lastErrorTarget = errorTarget
    }

    private fun scrollToValidationError(state: AddPlaceUiState) {
        val field = when {
            state.nameError != null -> binding.labelName
            state.categoryError != null -> binding.labelCategory
            state.scheduleError != null -> binding.groupSchedule
            state.addressError != null -> binding.labelAddress
            else -> return
        }
        binding.addScroll.smoothScrollTo(0, field.top)
    }

    /** Opening hours for a place, start and end for an event; nothing before a category is chosen. */
    private fun renderSchedule(state: AddPlaceUiState) {
        val isEvent = state.category?.isEvent == true
        binding.groupSchedule.isVisible = state.category != null
        binding.groupHours.isVisible = !isEvent
        binding.groupEventTime.isVisible = isEvent
        scheduleButtons.forEach { (field, button) ->
            val value = state.schedule[field]
            val label = getString(field.label)
            button.text = when {
                value == null -> label
                field.isDate -> SimpleDateFormat("d MMM yyyy", TURKISH).apply { timeZone = TimeZone.getTimeZone("UTC") }
                    .format(pickerDateFormat().parse(value)!!)
                else -> value
            }
            // The text alone ("21:00") would not tell a screen reader which time it is.
            button.contentDescription = if (value == null) label else "$label: ${button.text}"
            button.isEnabled = state.canEditDetails
        }
        binding.buttonClearHours.isVisible = state.canEditDetails &&
            (ScheduleField.OPENS in state.schedule || ScheduleField.CLOSES in state.schedule)
        binding.buttonClearEnd.isVisible = state.canEditDetails &&
            (ScheduleField.END_DATE in state.schedule || ScheduleField.END_TIME in state.schedule)
        binding.textScheduleError.isVisible = state.scheduleError != null
        state.scheduleError?.let(binding.textScheduleError::setText)
    }

    private fun renderPhoto(state: AddPlaceUiState) {
        binding.groupPhotoSection.isVisible = state.canHavePhoto
        val photo = state.photo
        if (photo !== renderedPhoto) {
            photoRequest?.dispose()
            photoRequest = photo?.let { binding.imagePhoto.load(it.bytes) }
            if (photo == null) binding.imagePhoto.setImageDrawable(null)
            renderedPhoto = photo
        }
        // Either the empty photo area or the preview with its two buttons.
        binding.buttonChoosePhoto.isVisible = photo == null
        binding.groupPhoto.isVisible = photo != null
        binding.textPhotoName.text = photo?.name.orEmpty()
        listOf(binding.buttonChoosePhoto, binding.buttonChangePhoto, binding.buttonRemovePhoto)
            .forEach { it.isEnabled = state.canEditPhoto }
        binding.textPhotoError.isVisible = state.photoError != null
        state.photoError?.let(binding.textPhotoError::setText)
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onResume() {
        super.onResume()
        binding.locationMap.onResume()
    }

    override fun onPause() {
        binding.locationMap.onPause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // Before its first layout the map reports the center 0, 0. Nothing is saved then, and
        // the recreated map opens at the chosen location, which the ViewModel keeps.
        _binding?.locationMap?.takeIf { it.isLayoutOccurred }?.let { map ->
            outState.putDouble(MAP_LATITUDE, map.mapCenter.latitude)
            outState.putDouble(MAP_LONGITUDE, map.mapCenter.longitude)
            outState.putDouble(MAP_ZOOM, map.zoomLevelDouble)
        }
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        photoRequest?.dispose()
        photoRequest = null
        renderedPhoto = null
        categoryChips = emptyMap()
        scheduleButtons = emptyMap()
        binding.locationMap.onDetach()
        locationMarker = null
        lastErrorTarget = null
        lastSaveError = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val DEFAULT_ZOOM = 15.0

        /** The pin's tip is at 88 of the icon's 96 units; the space below it is empty. */
        private const val PIN_TIP = 88f / 96f
        private const val MAP_LATITUDE = "addMapLatitude"
        private const val MAP_LONGITUDE = "addMapLongitude"
        private const val MAP_ZOOM = "addMapZoom"
    }
}
