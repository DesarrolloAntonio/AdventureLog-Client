package com.desarrollodroide.adventurelog

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import com.desarrollodroide.adventurelog.core.common.keepUserDataOutOfLogs
import com.desarrollodroide.adventurelog.di.androidUiModule
import com.desarrollodroide.adventurelog.di.appModule
import com.desarrollodroide.adventurelog.di.flavorModule
import com.desarrollodroide.adventurelog.feature.settings.platform.AndroidPlatformActions
import com.desarrollodroide.adventurelog.feature.settings.platform.PlatformActionsProvider
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin

class AdventureLogApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        if (!isDebuggable()) keepUserDataOutOfLogs()
        setStrictModePolicy()

        PlatformActionsProvider.setPlatformActions(AndroidPlatformActions(this))

        startKoin {
            if (isDebuggable()) {
                androidLogger()
            }
            androidContext(applicationContext)
            // flavorModule differs per flavor: play registers the Google Maps engine, fdroid nothing.
            modules(appModule, androidUiModule, flavorModule)
        }
    }

    private fun isDebuggable(): Boolean =
        0 != applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE

    private fun setStrictModePolicy() {
        if (isDebuggable()) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectAll()
                    .penaltyLog()
                    .build(),
            )
        }
    }
}