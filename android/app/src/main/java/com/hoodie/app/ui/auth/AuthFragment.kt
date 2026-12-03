package com.hoodie.app.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.hoodie.app.databinding.FragmentAuthBinding

/**
 * Giriş / kayıt ekranı.
 *
 * Şu an yalnızca yer tutucu düzeni gösterir.
 */
class AuthFragment : Fragment() {

    // ViewBinding: düzen yalnızca onCreateView ile onDestroyView arasında yaşar,
    // bu yüzden bellek sızıntısını önlemek için onDestroyView'da null yapılır.
    private var _binding: FragmentAuthBinding? = null
    private val binding get() = _binding!!

    // Fragment'a bağlı ViewModel (fragment-ktx'in viewModels() temsilcisi).
    @Suppress("unused")
    private val viewModel: AuthViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentAuthBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // TODO: Form alanlarını bağla; başarılı girişte R.id.action_auth_to_explore ile Keşfet ekranına geç.
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
