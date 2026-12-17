package com.hoodie.app

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.navigateUp
import androidx.navigation.ui.setupActionBarWithNavController
import com.hoodie.app.databinding.ActivityMainBinding
import com.hoodie.app.util.TokenStore

/**
 * The app's single Activity. It shows no content of its own; the screens are the
 * Fragments defined in nav_graph.xml, swapped inside the NavHostFragment.
 * Owner: Person A.
 *
 * Besides hosting the screens it decides the first screen: with a stored token the app
 * opens directly on the explore screen, otherwise on the login screen.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private lateinit var appBarConfiguration: AppBarConfiguration

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Apps targeting Android 15+ (targetSdk 35+) draw edge to edge; padding keeps the
        // content from ending up under the status and navigation bars.
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            insets
        }

        // Use the toolbar as the ActionBar; its title comes from the label in nav_graph.xml.
        setSupportActionBar(binding.toolbar)
        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHost.navController

        // The graph is set here instead of in activity_main.xml so the start screen can be
        // chosen at runtime. The token is only checked locally: if it has expired, the
        // first protected request gets 401 and the app goes to the login screen then.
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
    }

    /** Pressing the toolbar's up arrow goes back to the previous screen. */
    override fun onSupportNavigateUp(): Boolean =
        navController.navigateUp(appBarConfiguration) || super.onSupportNavigateUp()
}
