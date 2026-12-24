package com.hoodie.app.ui.map

import android.content.Context
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import java.io.File

/** Configure the shared app-private tile cache before inflating an osmdroid MapView. */
internal fun prepareMapCache(context: Context) {
    val basePath = File(context.filesDir, "osmdroid")
    val tileCache = File(basePath, "tiles").apply { mkdirs() }
    Configuration.getInstance().apply {
        osmdroidBasePath = basePath
        osmdroidTileCache = tileCache
    }
}

/** Both map screens use the same HTTPS tiles, app User-Agent and normal tile caching. */
internal fun MapView.configureHoodieMap() {
    setTileSource(XYTileSource("Mapnik", 0, 19, 256, ".png", arrayOf("https://tile.openstreetmap.org/")))
    setMultiTouchControls(true)
    // No +/- buttons: they would overlap the app's own floating buttons. Pinching and
    // double tapping still zoom.
    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
}
