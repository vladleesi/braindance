// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.config

import androidx.compose.runtime.staticCompositionLocalOf
import dev.vladleesi.braindanceapp.BuildKonfig

/** Shown next to the version in staging builds, so testers know which revision they run. */
val AppEndpoints.sourceCommit: String? get() = BuildKonfig.SOURCE_COMMIT.takeIf { staging && it.isNotEmpty() }

/**
 * The running app's endpoints for UI code, provided once at the root (see BraindanceApp). Previews and tests without it
 * get no backend and no web app, never production.
 */
val LocalAppEndpoints =
    staticCompositionLocalOf { AppEndpoints(apiBaseUrl = "", webOrigin = "", googleWebClientId = "", staging = true) }
