// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.runtime.Composable
import org.koin.core.module.Module

@Composable
internal expect fun rememberPlatformCredentials(): PlatformCredentials

/** What this platform's credential bridge adds to the graph: App Check through the iOS app's bridge, else nothing. */
internal expect fun platformCredentialsModule(): Module
