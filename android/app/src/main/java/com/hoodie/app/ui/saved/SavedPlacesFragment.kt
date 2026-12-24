package com.hoodie.app.ui.saved

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.hoodie.app.R
import com.hoodie.app.databinding.FragmentSavedPlacesBinding
import kotlinx.coroutines.launch

/**
 * Saved places screen: the favorites stored in Room, so it also works without a connection.
 * Owner: Person C. Tapping a row opens the detail screen (action_saved_to_detail).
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

        val adapter = SavedPlacesAdapter { placeId ->
            val nav = findNavController()
            // A second tap can arrive after the first one already moved us to the detail screen;
            // navigating from there would crash. Navigate only while this screen is still shown.
            if (nav.currentDestination?.id == R.id.savedPlacesFragment) {
                nav.navigate(
                    R.id.action_saved_to_detail,
                    Bundle().apply { putLong("placeId", placeId) },
                )
            }
        }
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter
        binding.buttonSync.setOnClickListener { viewModel.sync() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.places.collect { places ->
                        // null = Room has not answered yet: show neither the list nor "empty".
                        val loaded = places != null
                        adapter.submitList(places.orEmpty())
                        binding.textEmpty.visibility =
                            if (loaded && places.isNullOrEmpty()) View.VISIBLE else View.GONE
                    }
                }
                launch { viewModel.isSyncing.collect { binding.buttonSync.isEnabled = !it } }
                launch {
                    viewModel.syncResults.collect { result ->
                        val message = when (result) {
                            SyncResult.DONE -> R.string.saved_sync_done
                            SyncResult.FAILED -> R.string.saved_sync_failed
                        }
                        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
