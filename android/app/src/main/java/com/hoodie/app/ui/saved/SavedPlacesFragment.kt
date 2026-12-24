package com.hoodie.app.ui.saved

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.divider.MaterialDividerItemDecoration
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import com.hoodie.app.R
import com.hoodie.app.data.remote.dto.UserDto
import com.hoodie.app.databinding.FragmentSavedPlacesBinding
import com.hoodie.app.ui.add.AddPlaceNavigation
import com.hoodie.app.ui.detail.TURKISH
import com.hoodie.app.util.limitContentWidth
import kotlinx.coroutines.launch

/**
 * Saved places and profile screen. The top shows the signed-in user and the logout button,
 * the tabs below it switch between two lists:
 *  - the favorites stored in Room, which also work without a connection,
 *  - the places and events the user has added, which can be changed or deleted here.
 * Tapping a row opens the detail screen (action_saved_to_detail).
 */
class SavedPlacesFragment : Fragment() {

    // ViewBinding: the layout only lives between onCreateView and onDestroyView,
    // so it is set to null in onDestroyView to avoid a memory leak.
    private var _binding: FragmentSavedPlacesBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SavedPlacesViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentSavedPlacesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recycler.limitContentWidth()
        binding.groupProfile.limitContentWidth()

        val adapter = SavedPlacesAdapter(
            onClick = { placeId ->
                navigateOnce(R.id.action_saved_to_detail, Bundle().apply { putLong("placeId", placeId) })
            },
            onOptions = ::showOptions,
        )
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter
        // Thin line between two rows, lined up with the 16dp screen margins.
        binding.recycler.addItemDecoration(
            MaterialDividerItemDecoration(requireContext(), MaterialDividerItemDecoration.VERTICAL).apply {
                isLastItemDecorated = false
                val margin = resources.getDimensionPixelSize(R.dimen.screen_margin)
                dividerInsetStart = margin
                dividerInsetEnd = margin
            },
        )
        setUpTabs()
        setUpSyncMenu()
        binding.buttonLogout.setOnClickListener { viewModel.logout() }
        binding.buttonRetry.setOnClickListener { viewModel.sync(announceSuccess = false) }
        childFragmentManager.setFragmentResultListener(DeletePlaceDialog.RESULT, viewLifecycleOwner) { _, result ->
            viewModel.deletePlace(result.getLong(DeletePlaceDialog.PLACE_ID))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.state.collect { state ->
                        adapter.submitList(state.rows.orEmpty())
                        renderPlaceholder(state)
                    }
                }
                launch { viewModel.user.collect(::renderProfile) }
                // Rebuilding the menu applies the new state to the sync button.
                launch { viewModel.isSyncing.collect { requireActivity().invalidateMenu() } }
                launch {
                    viewModel.messages.collect { message ->
                        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    /** One tab per list; the ViewModel remembers which one is selected. */
    private fun setUpTabs() {
        SavedTab.entries.forEach { tab ->
            binding.tabs.addTab(binding.tabs.newTab().setText(tab.label), tab == viewModel.state.value.tab)
        }
        // Added after the tabs, so adding them does not count as a selection by the user.
        binding.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = viewModel.selectTab(SavedTab.entries[tab.position])
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
    }

    private fun renderProfile(user: UserDto?) {
        binding.textUserName.text = user?.displayName.orEmpty()
        binding.textUserEmail.text = user?.email.orEmpty()
        // The first letter stands in for a profile picture.
        binding.textAvatar.text = user?.displayName?.trim()?.take(1)?.uppercase(TURKISH).orEmpty()
    }

    /** What is shown instead of rows: progress, an error with a retry button, or "nothing yet". */
    private fun renderPlaceholder(state: SavedUiState) {
        binding.progress.isVisible = state.rows == null && !state.loadFailed
        binding.groupEmpty.isVisible = state.loadFailed || state.rows?.isEmpty() == true
        binding.buttonRetry.isVisible = state.loadFailed
        binding.imageEmpty.setImageResource(
            if (state.tab == SavedTab.FAVORITES) R.drawable.ic_favorite else R.drawable.ic_location,
        )
        binding.textEmpty.setText(
            when {
                state.loadFailed -> R.string.saved_own_error
                state.tab == SavedTab.FAVORITES -> R.string.saved_empty
                else -> R.string.saved_own_empty
            },
        )
    }

    /** The menu behind the three dots of an own place. */
    private fun showOptions(anchor: View, row: SavedRow) {
        PopupMenu(requireContext(), anchor, Gravity.END).apply {
            inflate(R.menu.menu_own_place)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.action_edit ->
                        navigateOnce(R.id.action_saved_to_edit, AddPlaceNavigation.editArguments(row.id))
                    R.id.action_delete ->
                        DeletePlaceDialog.newInstance(row.id, row.name).show(childFragmentManager, DeletePlaceDialog.RESULT)
                }
                true
            }
            show()
        }
    }

    /**
     * A second tap can arrive after the first one already moved us to another screen;
     * navigating from there would crash. Navigate only while this screen is still shown.
     */
    private fun navigateOnce(action: Int, arguments: Bundle) {
        val nav = findNavController()
        if (nav.currentDestination?.id == R.id.savedPlacesFragment) nav.navigate(action, arguments)
    }

    /** Adds the sync button to the Activity's toolbar while this screen is visible. */
    private fun setUpSyncMenu() {
        requireActivity().addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.menu_saved, menu)
            }

            override fun onPrepareMenu(menu: Menu) {
                // No second sync while one is running; the icon is faded meanwhile.
                val item = menu.findItem(R.id.action_sync) ?: return
                item.isEnabled = !viewModel.isSyncing.value
                item.icon?.mutate()?.alpha = if (item.isEnabled) 255 else 97
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                if (menuItem.itemId != R.id.action_sync) return false
                viewModel.sync()
                return true
            }
        }, viewLifecycleOwner, Lifecycle.State.STARTED)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
