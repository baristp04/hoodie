package com.hoodie.app

import android.app.Application
import com.hoodie.app.util.TokenStore
import org.osmdroid.config.Configuration

/**
 * Application class: runs once when the process starts, before any screen.
 * It is registered in AndroidManifest.xml with android:name=".HoodieApp".
 */
class HoodieApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // OpenStreetMap tile servers require a User-Agent that identifies the app making
        // the request; otherwise requests may be blocked. The package name is used.
        Configuration.getInstance().userAgentValue = packageName

        // Open the token storage before any Activity or ViewModel can make a request.
        // This also matters when Android restores the app after killing its process:
        // the restored screen may call the API straight away, and its request must
        // already carry the stored token.
        TokenStore.init(this)
    }
}
