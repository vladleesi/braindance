// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import io.ktor.client.fetchOptions
import org.koin.core.module.Module
import org.koin.dsl.module
import org.w3c.fetch.INCLUDE
import org.w3c.fetch.RequestCredentials

internal actual fun platformAuthModule(): Module =
    module {
        single<TokenStore> { BrowserTokenStore() }
        single<RefreshLock> { BrowserRefreshLock() }
        // Only the auth routes get cookies: the refresh, sign-in binding, and pending second-factor cookies live there.
        single { CredentialPolicy { fetchOptions { credentials = RequestCredentials.INCLUDE } } }
        // Browsers are named by the backend from their user agent.
        single { DeviceName { null } }
    }
