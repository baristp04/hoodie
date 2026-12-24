package com.hoodie.app.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.hoodie.app.R
import com.hoodie.app.databinding.FragmentAuthBinding
import com.hoodie.app.util.limitContentWidth
import com.hoodie.app.util.showError
import kotlinx.coroutines.launch

/**
 * Login / register screen (Person A).
 *
 * The fragment only draws [AuthUiState] and forwards user actions to [AuthViewModel];
 * validation, the network call and storing the token happen in the ViewModel and
 * AuthRepository. After a successful login it opens the explore screen and removes
 * itself from the back stack (action_auth_to_explore pops authFragment), so the back
 * button does not lead back here.
 */
class AuthFragment : Fragment() {

    // ViewBinding: the layout only lives between onCreateView and onDestroyView,
    // so the reference is set to null in onDestroyView to avoid a memory leak.
    private var _binding: FragmentAuthBinding? = null
    private val binding get() = _binding!!

    // ViewModel scoped to this fragment (by viewModels() from fragment-ktx).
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
        binding.authColumn.limitContentWidth()

        binding.buttonSubmit.setOnClickListener { submit() }
        binding.buttonToggleMode.setOnClickListener { viewModel.toggleMode() }

        // "Done" on the keyboard in the password field submits the form as well.
        binding.inputPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit()
                true
            } else {
                false
            }
        }

        // Collect the state only while the view is visible (STARTED). repeatOnLifecycle stops
        // collecting when the screen goes to the background and restarts it when it returns.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }
    }

    /**
     * Typing into a field makes old error messages stale, so they are removed.
     *
     * The listeners are added here and not in onViewCreated: Android puts the typed texts
     * back into the fields between those two calls (after rotation), and that would count
     * as typing and wipe the errors the user has not read yet.
     */
    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        listOf(binding.inputEmail, binding.inputPassword, binding.inputDisplayName).forEach { field ->
            field.doAfterTextChanged {
                // Avoid a state update on every key press when there is nothing to clear.
                val s = viewModel.state.value
                if (s.emailError != null || s.passwordError != null || s.displayNameError != null || s.formError != null) {
                    viewModel.clearErrors()
                }
            }
        }
    }

    /** Reads the fields and hands them to the ViewModel. */
    private fun submit() {
        viewModel.submit(
            email = binding.inputEmail.text?.toString().orEmpty(),
            password = binding.inputPassword.text?.toString().orEmpty(),
            displayName = binding.inputDisplayName.text?.toString().orEmpty(),
        )
    }

    /** Puts the whole state on the screen. Called again whenever the state changes. */
    private fun render(state: AuthUiState) {
        if (state.isSignedIn) {
            // Check the current destination first: the state can be delivered again (e.g.
            // after rotation) and navigating twice from a destination that is gone crashes.
            val navController = findNavController()
            if (navController.currentDestination?.id == R.id.authFragment) {
                navController.navigate(R.id.action_auth_to_explore)
            }
            return
        }

        val isLogin = state.isLoginMode
        binding.textHeadline.setText(if (isLogin) R.string.auth_headline_login else R.string.auth_headline_register)
        binding.textSubtitle.setText(if (isLogin) R.string.auth_subtitle_login else R.string.auth_subtitle_register)
        binding.buttonSubmit.setText(if (isLogin) R.string.auth_button_login else R.string.auth_button_register)
        binding.buttonToggleMode.setText(if (isLogin) R.string.auth_toggle_to_register else R.string.auth_toggle_to_login)
        binding.groupDisplayName.isVisible = !isLogin

        // Field errors appear under the field (showError); null removes them.
        binding.layoutEmail.showError(state.emailError)
        binding.layoutPassword.showError(state.passwordError)
        binding.layoutDisplayName.showError(state.displayNameError)

        binding.textFormError.isVisible = state.formError != null
        state.formError?.let(binding.textFormError::setText)

        // Loading: disable the inputs so a second request cannot be started, show progress.
        binding.buttonSubmit.isEnabled = !state.isLoading
        binding.buttonToggleMode.isEnabled = !state.isLoading
        binding.layoutEmail.isEnabled = !state.isLoading
        binding.layoutPassword.isEnabled = !state.isLoading
        binding.layoutDisplayName.isEnabled = !state.isLoading
        binding.progress.visibility = if (state.isLoading) View.VISIBLE else View.INVISIBLE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
