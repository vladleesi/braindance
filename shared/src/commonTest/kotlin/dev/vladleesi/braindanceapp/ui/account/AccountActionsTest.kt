// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the apps tell the Account rows about the device: its providers, its passkeys, and that Apple stays hidden. */
class AccountActionsTest {
    private class Credentials(
        override val nativeProviders: Set<NativeProvider>,
        override val redirectProviders: Set<NativeProvider>,
        override val supportsPasskeys: Boolean,
    ) : PlatformCredentials {
        override suspend fun credential(
            provider: NativeProvider,
            nonce: String,
        ): ProviderCredential = error("not called")

        override suspend fun getPasskey(optionsJson: String): String = error("not called")

        override suspend fun createPasskey(optionsJson: String): String = error("not called")

        override fun redirect(url: String) = error("not called")
    }

    private fun actions(credentials: PlatformCredentials?) =
        AccountActions(viewModel = null, credentials = credentials, emailSupport = {})

    @Test
    fun appleIsNeverListedEvenWhenTheDeviceCouldConnectIt() {
        val everything = Credentials(NativeProvider.entries.toSet(), NativeProvider.entries.toSet(), true)

        assertFalse(actions(everything).rowOptions.showApple)
        assertFalse(actions(null).rowOptions.showApple)
    }

    @Test
    fun theLinkableProvidersAreTheNativeAndTheRedirectOnes() {
        val credentials =
            Credentials(setOf(NativeProvider.Google), setOf(NativeProvider.Apple), supportsPasskeys = false)

        val options = actions(credentials).rowOptions

        assertEquals(setOf(NativeProvider.Google, NativeProvider.Apple), options.linkableProviders)
        assertFalse(options.passkeysSupported)
    }

    @Test
    fun aDeviceThatSupportsPasskeysSaysSo() {
        val credentials = Credentials(emptySet(), emptySet(), supportsPasskeys = true)

        assertTrue(actions(credentials).rowOptions.passkeysSupported)
    }

    @Test
    fun withoutCredentialsNothingIsLinkableAndNoPasskeyIsSupported() {
        val options = actions(null).rowOptions

        assertEquals(emptySet(), options.linkableProviders)
        assertFalse(options.passkeysSupported)
    }

    @Test
    fun signInAgainIsRememberedForThePageThatSeesTheSessionEnd() {
        val actions = actions(null)
        assertFalse(actions.signingInAgain, "a page starts as an ordinary sign-out would leave it")

        actions.signInAgain()

        assertTrue(actions.signingInAgain)
    }

    @Test
    fun aSignOutThatIsCancelledForgetsTheWishToSignInAgain() {
        val actions = actions(null)
        actions.signInAgain()

        actions.cancelSignOut()

        assertFalse(actions.signingInAgain, "a later sign-out must not be taken for \"Sign in again\"")
    }
}
