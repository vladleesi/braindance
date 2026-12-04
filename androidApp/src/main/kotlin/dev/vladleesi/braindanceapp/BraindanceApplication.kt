// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp

import android.app.Application
import android.content.pm.ApplicationInfo
import dev.vladleesi.braindanceapp.data.config.AppEnvironment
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
            environment = if (BuildConfig.PRODUCTION_API) AppEnvironment.Production else AppEnvironment.Staging,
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
