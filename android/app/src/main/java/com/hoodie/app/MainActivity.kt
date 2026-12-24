package com.hoodie.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.navigateUp
import androidx.navigation.ui.setupActionBarWithNavController
import com.hoodie.app.data.repo.AuthRepository
import com.hoodie.app.databinding.ActivityMainBinding
import com.hoodie.app.util.TokenStore
import com.hoodie.app.util.isWidthCramped
import kotlinx.coroutines.launch

/**
 * The app's single Activity. It shows no content of its own; the screens are the
 * Fragments defined in nav_graph.xml, swapped inside the NavHostFragment.
 * Owner: Person A.
 *
 * Besides hosting the screens it owns the signed-in/signed-out flow:
 *  - it picks the first screen (explore with a stored token, login without one),
 *  - it checks the stored token with the server once at startup (GET /auth/me),
 *  - it returns to the login screen whenever the token disappears, whether by logout
 *    or because a protected request got 401 (see ApiClient). Feature screens therefore
 *    never have to handle "session expired" themselves.
 *
 * It also decides which screens show the shared toolbar (see [SCREENS_WITH_TOOLBAR]).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private lateinit var appBarConfiguration: AppBarConfiguration

    private val authRepository = AuthRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Apps targeting Android 15+ (targetSdk 35+) draw edge to edge; padding keeps the
        // content from ending up under the status and navigation bars.
        // The app is always light, so the bar icons must be dark even on a device in dark
        // mode; the default style would follow the device and draw white icons on white.
        val lightBars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = lightBars, navigationBarStyle = lightBars)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            // ime() = the keyboard: it shrinks the screen, so the focused field and the fixed
            // save button of the add place screen stay above it.
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime(),
            )
            view.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            insets
        }

        // Use the toolbar as the ActionBar; its title comes from the label in nav_graph.xml.
        setSupportActionBar(binding.toolbar)
        // With a large font on a narrow phone "Kaydedilenler" only fits in a smaller size.
        if (isWidthCramped()) {
            binding.toolbar.setTitleTextAppearance(this, R.style.TextAppearance_Hoodie_BodyLarge_Medium)
        }
        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHost.navController

        // The graph is set here instead of in activity_main.xml so the start screen can be
        // chosen at runtime. The token is only checked locally here; the server check below
        // runs in the background so the first screen appears without waiting for the network.
        // After a rotation or a process restart, setGraph restores the saved back stack,
        // so the user stays on the screen they were on.
        val graph = navController.navInflater.inflate(R.navigation.nav_graph)
        graph.setStartDestination(
            if (TokenStore.getToken() != null) R.id.exploreMapFragment else R.id.authFragment,
        )
        navController.setGraph(graph, null)

        // No "up" arrow on the top-level screens.
        appBarConfiguration = AppBarConfiguration(setOf(R.id.authFragment, R.id.exploreMapFragment))
        setupActionBarWithNavController(navController, appBarConfiguration)

        navController.addOnDestinationChangedListener { _, destination, _ ->
            binding.toolbarGroup.isVisible = destination.id in SCREENS_WITH_TOOLBAR
        }
        observeSession()

        // Check the stored token once per app start (not after every rotation). If the server
        // answers 401, the interceptor deletes the token and observeSession() below opens the
        // login screen. lifecycleScope cancels the request if the Activity is destroyed.
        if (savedInstanceState == null) {
            lifecycleScope.launch { authRepository.checkSession() }
        }
    }

    /**
     * Watches TokenStore.isLoggedIn and opens the login screen as soon as it turns false.
     *
     * popUpTo(graph, inclusive) removes every screen from the back stack, so after logout
     * (or a 401) the Back button closes the app instead of returning to a protected screen.
     *
     * Collecting only while STARTED means no navigation happens while the app is in the
     * background; because a StateFlow always holds its latest value, the change is still
     * picked up as soon as the app is visible again.
     */
    private fun observeSession() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                TokenStore.isLoggedIn.collect { loggedIn ->
                    if (!loggedIn && navController.currentDestination?.id != R.id.authFragment) {
                        navController.navigate(
                            R.id.authFragment,
                            null,
                            navOptions { popUpTo(navController.graph.id) { inclusive = true } },
                        )
                    }
                }
            }
        }
    }

    /** Pressing the toolbar's up arrow goes back to the previous screen. */
    override fun onSupportNavigateUp(): Boolean =
        navController.navigateUp(appBarConfiguration) || super.onSupportNavigateUp()

    private companion object {
        /** The other screens have no toolbar: they draw their own title or floating buttons. */
        val SCREENS_WITH_TOOLBAR = setOf(R.id.addPlaceFragment, R.id.savedPlacesFragment)
    }
}
