// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import org.koin.core.module.Module

/**
 * Each platform's [TokenStore], [RefreshLock], [CredentialPolicy], and [DeviceName]. [ClientAttestation] comes from
 * the host app when it has Firebase, and is [ClientAttestation.None] otherwise.
 */
internal expect fun platformAuthModule(): Module

/** What the backend shows in the session list for this device; null lets it name the browser from its user agent. */
fun interface DeviceName {
    fun get(): String?
}
