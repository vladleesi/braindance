// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.navigation.routes

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.ui.screens.AccountScreen
import dev.vladleesi.braindanceapp.ui.screens.SignInScreen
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

/** The signed-in account: sign-in methods, security, and devices. */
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
            modifier = modifier.padding(paddingValues),
        )
    }
}
