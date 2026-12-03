package com.hoodie.app

import android.app.Application
import org.osmdroid.config.Configuration

/**
 * Uygulama sınıfı: süreç başlarken, herhangi bir ekrandan önce bir kez çalışır.
 * AndroidManifest.xml'de android:name=".HoodieApp" ile tanımlanmıştır.
 */
class HoodieApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // OpenStreetMap karo sunucuları, istek yapan uygulamayı tanımlayan bir
        // User-Agent ister; aksi halde istekler engellenebilir. Paket adı kullanılır.
        Configuration.getInstance().userAgentValue = packageName
    }
}
