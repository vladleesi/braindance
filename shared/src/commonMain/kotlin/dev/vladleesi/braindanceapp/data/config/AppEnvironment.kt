// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.config

import dev.vladleesi.braindanceapp.BuildKonfig

/**
 * Which backend this app talks to. Only the production app (Android `release`, iOS Release) and the production web app
 * use [Production]; Android debug, staging, and benchmark builds, iOS Debug, and the staging web app use [Staging].
 * Each host passes its own: the shared library is compiled once for every Android build type.
 */
enum class AppEnvironment {
    Production,
    Staging,
    ;

    /**
     * The API base URL. Staging falls back to the configured URL only when no staging API is set, which the build
     * allows only for fixtures or an API on this computer, never for the production API.
     */
    val backendBaseUrl: String
        get() =
            when (this) {
                Production -> BuildKonfig.BACKEND_BASE_URL
                Staging -> BuildKonfig.STAGING_BACKEND_BASE_URL.ifEmpty { BuildKonfig.BACKEND_BASE_URL }
            }

    /** Shown next to the version in staging builds, so testers know which revision they run. */
    val sourceCommit: String? get() = BuildKonfig.SOURCE_COMMIT.takeIf { this == Staging && it.isNotEmpty() }

    companion object {
        /** The web app's environment, chosen when it is built (`WEB_ENVIRONMENT`). */
        val web: AppEnvironment get() = if (BuildKonfig.WEB_STAGING) Staging else Production
    }
}
