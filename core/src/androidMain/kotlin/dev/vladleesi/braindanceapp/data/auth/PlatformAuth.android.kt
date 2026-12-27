// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import android.content.Context
import android.os.Build
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformAuthModule(): Module =
    module {
        single<TokenStore> { EncryptedTokenStore(get<Context>()) }
        single { RefreshLock.None }
        single { CredentialPolicy.None }
        single { DeviceName { "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(MAX_DEVICE_NAME) } }
    }

private const val MAX_DEVICE_NAME = 60
