package com.hoodie.app.ui.add

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.hoodie.app.databinding.FragmentAddPlaceBinding

/**
 * Yeni mekan ekleme ekranı.
 *
 * Şu an yalnızca yer tutucu düzeni gösterir.
 */
class AddPlaceFragment : Fragment() {

    // ViewBinding: düzen yalnızca onCreateView ile onDestroyView arasında yaşar,
    // bu yüzden bellek sızıntısını önlemek için onDestroyView'da null yapılır.
    private var _binding: FragmentAddPlaceBinding? = null
    private val binding get() = _binding!!

    // Fragment'a bağlı ViewModel (fragment-ktx'in viewModels() temsilcisi).
    @Suppress("unused")
    private val viewModel: AddPlaceViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentAddPlaceBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // TODO: Ad, kategori, açıklama alanları; konumu haritadan veya mevcut konumdan seç; fotoğraf seç; kaydet sonrası geri dön.
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
