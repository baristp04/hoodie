package com.hoodie.app.ui.saved

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.hoodie.app.databinding.FragmentSavedPlacesBinding

/**
 * Kaydedilen (favori) mekanlar ekranı; Room sayesinde çevrimdışı da çalışır.
 *
 * Şu an yalnızca yer tutucu düzeni gösterir.
 */
class SavedPlacesFragment : Fragment() {

    // ViewBinding: düzen yalnızca onCreateView ile onDestroyView arasında yaşar,
    // bu yüzden bellek sızıntısını önlemek için onDestroyView'da null yapılır.
    private var _binding: FragmentSavedPlacesBinding? = null
    private val binding get() = _binding!!

    // Fragment'a bağlı ViewModel (fragment-ktx'in viewModels() temsilcisi).
    @Suppress("unused")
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
        // TODO: binding.recycler'a SavedPlacesAdapter bağla; öğeye dokununca action_saved_to_detail (bundle: placeId).
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
