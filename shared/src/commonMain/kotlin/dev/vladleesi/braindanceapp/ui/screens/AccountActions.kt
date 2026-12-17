// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountRowOptions
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountViewModel

/** Where a browser comes back to after connecting a provider. The marker in the address says how it went. */
private const val ACCOUNT_RETURN = "/account"

/** Binds the page to the ViewModel and the platform's credential pieces. */
internal class AccountActions(
    val viewModel: AccountViewModel?,
    val credentials: PlatformCredentials?,
    /** Starts an email to support, for someone who lost the second factor a step-up asks for. */
    val emailSupport: () -> Unit,
) {
    val passkeys: Boolean get() = credentials?.supportsPasskeys == true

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
