package com.hoodie.app.ui.explore

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.hoodie.app.databinding.FragmentExploreMapBinding

/**
 * Keşfet ekranı: kullanıcının konumu ve yakındaki mekanlar osmdroid haritasında gösterilir.
 *
 * Şu an yalnızca yer tutucu düzeni gösterir.
 */
class ExploreMapFragment : Fragment() {

    // ViewBinding: düzen yalnızca onCreateView ile onDestroyView arasında yaşar,
    // bu yüzden bellek sızıntısını önlemek için onDestroyView'da null yapılır.
    private var _binding: FragmentExploreMapBinding? = null
    private val binding get() = _binding!!

    // Fragment'a bağlı ViewModel (fragment-ktx'in viewModels() temsilcisi).
    @Suppress("unused")
    private val viewModel: ExploreMapViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentExploreMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // TODO: osmdroid MapView ekle (onResume/onPause'da mapView.onResume()/onPause() çağır), konum iznini iste, mekanları işaretçi (Marker) olarak göster. İşaretçiye dokununca action_explore_to_detail (bundle: placeId), ekle butonuyla action_explore_to_add, kaydedilenler için action_explore_to_saved.
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
