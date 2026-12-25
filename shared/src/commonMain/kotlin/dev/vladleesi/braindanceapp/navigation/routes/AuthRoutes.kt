// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation.routes

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.ui.account.AccountScreen
import dev.vladleesi.braindanceapp.ui.auth.SignInScreen
import kotlinx.serialization.Serializable

/** Sign-in and sign-up, opened from Profile; browsers also return here from Google and Apple. */
@Serializable
object SignInRoute : SingleInstanceRoute {
    @Composable
    override fun Content(
        modifier: Modifier,
        paddingValues: PaddingValues,
    ) {
        val navigator = LocalNavigator.current
        SignInScreen(
            onBackButtonPressed = { navigator.goBack() },
            onSignedIn = { navigator.goBack() },
            modifier = modifier.padding(paddingValues),
        )
    }
}

/**
 * Sign-in and security, the part of Settings that holds the account's sign-in methods, two-step verification, and
 * devices. The class keeps the name it had as the Account page, for devices that stored it.
 */
@Serializable
object AccountRoute : SingleInstanceRoute {
    @Composable
    override fun Content(
        modifier: Modifier,
        paddingValues: PaddingValues,
    ) {
        val navigator = LocalNavigator.current
        AccountScreen(
            onBackButtonPressed = { navigator.goBack() },
            // Without a session there is no account to show: Settings is, with only what a guest has. "Sign in again"
            // goes on to sign-in, which returns to Settings.
            onSignedOut = { signInAgain ->
                navigator.fallBackTo(ProfileRoute)
                if (signInAgain) navigator.navigate(SignInRoute)
            },
            modifier = modifier.padding(paddingValues),
        )
    }
}
