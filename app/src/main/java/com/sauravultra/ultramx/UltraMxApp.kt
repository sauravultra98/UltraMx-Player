package com.sauravultra.ultramx

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import com.sauravultra.ultramx.data.PreferencesManager
import com.sauravultra.ultramx.data.ThemeBrightness

class UltraMxApp : Application() {

    lateinit var prefs: PreferencesManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = PreferencesManager(this)
        applyNightMode(prefs.themeBrightness)
        createNotificationChannels()
    }

    fun applyNightMode(brightness: ThemeBrightness) {
        val mode = when (brightness) {
            ThemeBrightness.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            ThemeBrightness.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ThemeBrightness.DARK, ThemeBrightness.AMOLED -> AppCompatDelegate.MODE_NIGHT_YES
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val playbackChannel = NotificationChannel(
                CHANNEL_PLAYBACK,
                "Background Video Audio",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls for background video playback"
                setShowBadge(false)
            }
            val otaChannel = NotificationChannel(
                CHANNEL_OTA,
                "App Updates (OTA)",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for UltraMx Player updates"
            }
            nm.createNotificationChannel(playbackChannel)
            nm.createNotificationChannel(otaChannel)
        }
    }

    companion object {
        const val CHANNEL_PLAYBACK = "ultramx_playback"
        const val CHANNEL_OTA = "ultramx_ota"

        @Volatile
        lateinit var instance: UltraMxApp
            private set
    }
}
