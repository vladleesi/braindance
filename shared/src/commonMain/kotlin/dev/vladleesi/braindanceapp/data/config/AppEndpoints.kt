// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.config

import androidx.compose.runtime.staticCompositionLocalOf
import dev.vladleesi.braindanceapp.BuildKonfig

/**
 * Where this app's backend and web app live, fixed when the app starts. Each host builds it from its own build
 * settings: the Android store app (`release`) from its BuildConfig, every other Android build from its staging values;
 * iOS and the web app from this module's build, which only an Xcode Release build or the production web app fills with
 * production values. No build of the shared library holds both, so a development build cannot reach production.
 *
 * [webOrigin] is empty when the build sets no web app: links then open nothing in the app.
 */
data class AppEndpoints(
    val apiBaseUrl: String,
    val webOrigin: String,
    val googleWebClientId: String,
    val staging: Boolean,
) {
    /** Shown next to the version in staging builds, so testers know which revision they run. */
    val sourceCommit: String? get() = BuildKonfig.SOURCE_COMMIT.takeIf { staging && it.isNotEmpty() }

    companion object {
        /** iOS and the web app: the environment this module was built for. */
        val fromBuild: AppEndpoints
            get() =
                AppEndpoints(
                    apiBaseUrl = BuildKonfig.API_BASE_URL,
                    webOrigin = BuildKonfig.WEB_APP_ORIGIN,
                    googleWebClientId = BuildKonfig.GOOGLE_WEB_CLIENT_ID,
                    staging = BuildKonfig.STAGING,
                )
    }
}

/**
 * The running app's endpoints for UI code, provided once at the root (see BraindanceApp). Previews and tests without it
 * get no backend and no web app, never production.
 */
val LocalAppEndpoints =
    staticCompositionLocalOf { AppEndpoints(apiBaseUrl = "", webOrigin = "", googleWebClientId = "", staging = true) }
