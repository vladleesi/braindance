// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import org.koin.core.module.Module
import org.koin.dsl.module
import platform.UIKit.UIDevice

// App Check comes through the iOS app's credential bridge, which the shared module registers.
internal actual fun platformAuthModule(): Module =
    module {
        single<TokenStore> { KeychainTokenStore() }
        single { RefreshLock.None }
        single { CredentialPolicy.None }
        // The model ("iPhone", "iPad"): since iOS 16 the device's own name needs an entitlement.
        single { DeviceName { UIDevice.currentDevice.model } }
    }
