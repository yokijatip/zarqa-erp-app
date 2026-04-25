package com.yoki.zarqaproduction

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.google.android.gms.ads.MobileAds
import com.yoki.zarqaproduction.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.yoki.zarqaproduction.util.AppAnalytics
import timber.log.Timber

class ZarqaApp : Application() {

    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        configureFirestore()
        AppAnalytics.init(this)
        MobileAds.initialize(this)
        createNotificationChannels()
    }

    /**
     * Aktifkan Firestore disk persistence secara eksplisit.
     * Data di-cache ke disk (default 50 MB) — tersedia meski offline.
     * Setara dengan data-cache.svelte.ts di web tapi persisten lintas sesi.
     */
    private fun configureFirestore() {
        Firebase.firestore.firestoreSettings = firestoreSettings {
            setLocalCacheSettings(persistentCacheSettings {
                setSizeBytes(50L * 1024 * 1024) // 50 MB disk cache
            })
        }
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channel = NotificationChannel(
            ZarqaMessagingService.CHANNEL_BATCH,
            "Batch Produksi",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi batch produksi masuk"
            enableVibration(true)
        }

        manager.createNotificationChannel(channel)
    }
}
