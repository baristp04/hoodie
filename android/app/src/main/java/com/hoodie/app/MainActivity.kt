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

/**
 * Uygulamanın tek Activity'si. Kendisi ekran içeriği göstermez; ekranlar
 * nav_graph.xml'de tanımlı Fragment'lardır ve NavHostFragment içinde değişir.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private lateinit var appBarConfiguration: AppBarConfiguration

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 15+ (targetSdk 35+) uygulamaları kenardan kenara çizer;
        // durum ve gezinme çubuklarının altında kalmamak için iç boşluk veriyoruz.
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            insets
        }

        // Araç çubuğunu ActionBar olarak kullan; başlığı nav_graph'taki label'dan alır.
        setSupportActionBar(binding.toolbar)
        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHost.navController
        // Üst seviye ekranlarda "geri" oku gösterilmez.
        appBarConfiguration = AppBarConfiguration(setOf(R.id.authFragment, R.id.exploreMapFragment))
        setupActionBarWithNavController(navController, appBarConfiguration)
    }

    /** Araç çubuğundaki geri okuna basılınca bir önceki ekrana dön. */
    override fun onSupportNavigateUp(): Boolean =
        navController.navigateUp(appBarConfiguration) || super.onSupportNavigateUp()
}
