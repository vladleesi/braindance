// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.ui.auth.IosCredentials
import kotlinx.coroutines.suspendCancellableCoroutine
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.UIKit.UIDevice
import kotlin.coroutines.resume

internal actual fun platformAuthModule(): Module =
    module {
        single<TokenStore> { KeychainTokenStore() }
        single { RefreshLock.None }
        single { CredentialPolicy.None }
        // The model ("iPhone", "iPad"): since iOS 16 the device's own name needs an entitlement.
        single { DeviceName { UIDevice.currentDevice.model } }
        // The iOS app registers its bridge before Koin starts; App Check tokens come through it.
        IosCredentials.bridge?.let { bridge ->
            single<ClientAttestation> {
                ClientAttestation { limitedUse ->
                    suspendCancellableCoroutine { continuation ->
                        bridge.appCheckToken(limitedUse) { token -> continuation.resume(token) }
                    }
                }
            }
        }
    }
