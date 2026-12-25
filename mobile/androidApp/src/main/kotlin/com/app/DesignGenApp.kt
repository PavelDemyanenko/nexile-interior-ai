package com.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.app.data.network.AppContextHolder
import com.app.di.initKoin

class DesignGenApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Must be set before anything touches ApiConfig (it reads this once, lazily): the backend URL
        // differs per build type (see androidApp/build.gradle.kts), and an Android device has no env vars.
        System.setProperty("designgen.base.url", BuildConfig.API_BASE_URL)
        AppContextHolder.context = applicationContext
        initKoin()
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            "design_completion",
            "Готовность дизайна",
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}