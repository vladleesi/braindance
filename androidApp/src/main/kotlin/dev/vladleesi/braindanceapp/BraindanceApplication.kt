// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp

import android.app.Application
import android.content.pm.ApplicationInfo
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.koin.initKoin
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.logger.Level
import org.koin.dsl.module

class BraindanceApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val isDebugBuild = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        initKoin(
            // This build type's own values: only the store `release` build carries production's.
            endpoints =
                AppEndpoints(
                    apiBaseUrl = BuildConfig.API_BASE_URL,
                    webOrigin = BuildConfig.WEB_APP_ORIGIN,
                    googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
                    staging = BuildConfig.STAGING,
                ),
            androidConfig = {
                // Koin's detailed logging is for debugging; release builds report only errors.
                androidLogger(if (isDebugBuild) Level.DEBUG else Level.ERROR)
                androidContext(this@BraindanceApplication)
                appCheckAttestation(this@BraindanceApplication, isDebugBuild)?.let { attestation ->
                    modules(module { single { attestation } })
                }
            },
            isDebugBuild = isDebugBuild,
        )
    }
}
