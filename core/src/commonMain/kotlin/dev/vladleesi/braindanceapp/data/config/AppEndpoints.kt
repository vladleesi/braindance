// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.config

/**
 * Where this app's backend and web app live, fixed when the app starts. Each host builds it from its own build
 * settings: the Android store app (`release`) from its BuildConfig, every other Android build from its staging values,
 * iOS from the shared module's build, which only an Xcode Release build fills with production values, and the web app
 * from the settings its own build passes to `startBraindance`. No build holds both, so a development build cannot
 * reach production.
 *
 * [webOrigin] is empty when the build sets no web app: links then open nothing in the app.
 */
data class AppEndpoints(
    val apiBaseUrl: String,
    val webOrigin: String,
    val googleWebClientId: String,
    val staging: Boolean,
) {
    /** Where the shared module adds the endpoints of its own build (`AppEndpoints.fromBuild`). */
    companion object
}
