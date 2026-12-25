// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp

import dev.vladleesi.braindanceapp.data.config.AppEndpoints

/** iOS: the environment this module was built for. */
val AppEndpoints.Companion.fromBuild: AppEndpoints
    get() =
        AppEndpoints(
            apiBaseUrl = BuildKonfig.API_BASE_URL,
            webOrigin = BuildKonfig.WEB_APP_ORIGIN,
            googleWebClientId = BuildKonfig.GOOGLE_WEB_CLIENT_ID,
            staging = BuildKonfig.STAGING,
        )
