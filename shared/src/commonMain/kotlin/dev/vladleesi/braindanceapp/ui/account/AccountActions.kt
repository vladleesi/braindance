// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.routes.SettingsSection
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials

/** Where a browser comes back to after connecting a provider. The marker in the address says how it went. */
private val ACCOUNT_RETURN = AppPage.Settings(SettingsSection.Security).toWebPath()

/** Binds the page to the ViewModel and the platform's credential pieces. */
internal class AccountActions(
    val viewModel: AccountViewModel?,
    val credentials: PlatformCredentials?,
    /** Starts an email to support, for someone who lost the second factor a step-up asks for. */
    val emailSupport: () -> Unit,
) {
    val passkeys: Boolean get() = credentials?.supportsPasskeys == true

    /**
     * Whether the sign-out that is running was asked for by "Sign in again". Then the page that sees the session end
     * goes to sign-in and not to Settings. A sign-out that is cancelled clears it, so a later one does not take it on.
     */
    var signingInAgain: Boolean = false
        private set

    /** Ends the session on purpose, so that the page leaves for sign-in. */
    fun signInAgain() {
        signingInAgain = true
        viewModel?.signOut()
    }

    /** Stops a sign-out that waits for library changes to be sent, and with it the wish to sign in after. */
    fun cancelSignOut() {
        signingInAgain = false
        viewModel?.cancelSignOut()
    }

    /**
     * What this device can do, which decides the rows the page lists. Apple is hidden until there is a paid Apple
     * developer team to sign in with, so even a connected Apple identity is not listed.
     */
    val rowOptions: AccountRowOptions
        get() =
            AccountRowOptions(
                linkableProviders = credentials?.let { it.nativeProviders + it.redirectProviders }.orEmpty(),
                passkeysSupported = passkeys,
                showApple = false,
            )

    /** Connects [provider]: with the device's own sign-in sheet where it has one, else through the provider's page. */
    fun link(provider: NativeProvider) {
        val credentials = credentials ?: return
        if (provider in credentials.nativeProviders) {
            viewModel?.link(provider) { nonce -> credentials.credential(provider, nonce) }
        } else if (provider in credentials.redirectProviders) {
            viewModel?.linkInBrowser(provider, ACCOUNT_RETURN, credentials::redirect)
        }
    }

    fun addPasskey() {
        val credentials = credentials ?: return
        viewModel?.addPasskey(credentials::createPasskey)
    }

    fun stepUpWithPasskey() {
        val credentials = credentials ?: return
        viewModel?.stepUpWithPasskey(credentials::getPasskey)
    }
}
