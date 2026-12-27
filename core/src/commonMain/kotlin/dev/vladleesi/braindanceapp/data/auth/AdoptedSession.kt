// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

/**
 * What the refresh that turned a provider's cookie into a session ([SessionManager.adoptCookieSession]) said about the
 * account. It is handed to the caller and kept nowhere: no state, storage or view holds it.
 */
class AdoptedSession(
    /** Whether the backend made the account with this sign-in. False also when an older backend does not say. */
    val isNewAccount: Boolean,
)
