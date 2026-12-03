package com.hoodie.app.ui.detail

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.hoodie.app.databinding.FragmentPlaceDetailBinding

/**
 * Mekan detay ekranı: bilgiler, fotoğraflar (Coil), yorumlar ve puan.
 *
 * Şu an yalnızca yer tutucu düzeni gösterir.
 */
class PlaceDetailFragment : Fragment() {

    // ViewBinding: düzen yalnızca onCreateView ile onDestroyView arasında yaşar,
    // bu yüzden bellek sızıntısını önlemek için onDestroyView'da null yapılır.
    private var _binding: FragmentPlaceDetailBinding? = null
    private val binding get() = _binding!!

    // Fragment'a bağlı ViewModel (fragment-ktx'in viewModels() temsilcisi).
    @Suppress("unused")
    private val viewModel: PlaceDetailViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentPlaceDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // TODO: requireArguments().getLong("placeId") ile mekanı yükle; binding.recycler'a ReviewAdapter bağla; yorum + 1-5 puan formu, favori butonu.
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
