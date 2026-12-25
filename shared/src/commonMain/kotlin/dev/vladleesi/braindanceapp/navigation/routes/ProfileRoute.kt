// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation.routes

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.ui.profile.OwnProfileViewModel
import dev.vladleesi.braindanceapp.ui.profile.ProfileSettingsScreen
import dev.vladleesi.braindanceapp.ui.profile.SettingsScreen
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Settings (`/settings`), opened from the profile button on top-level screens, on top of the current tab. The class
 * keeps the name it had as the Profile page, since devices store routes by class name: a saved back stack from before
 * Settings opens it. Its parts are [SettingsProfileRoute] (`/settings/profile`, editing the public profile) and
 * [AccountRoute] (`/settings/security`). The public profile itself, the player's own or anyone's, is [UserRoute]
 * (`/u/{username}`).
 */
@Serializable
object ProfileRoute : SingleInstanceRoute {
    @Composable
    override fun Content(
        modifier: Modifier,
        paddingValues: PaddingValues,
    ) {
        val navigator = LocalNavigator.current
        // The account card at the top of Settings opens the player's public profile, which lives at their username. So
        // Settings asks for the username on opening (a read kept for 30 seconds, and none for a guest). With a username
        // the card opens `/u/{username}`. Without one, while it is still read, or when the read fails, it opens Public
        // profile, where the username is chosen. The view model is scoped to this page and forgets the username when
        // the account changes, so another account never opens the one before.
        val ownProfile = koinViewModel<OwnProfileViewModel>()
        LaunchedEffect(ownProfile) { ownProfile.refresh() }
        val ownHandle by ownProfile.handle.collectAsStateWithLifecycle()
        SettingsScreen(
            onBackButtonPressed = { navigator.goBack() },
            onSignIn = { navigator.navigate(SignInRoute) },
            onOpenProfile = { navigator.navigate(SettingsProfileRoute) },
            onOpenOwnProfile = { navigator.navigate(ownHandle?.let { UserRoute(it) } ?: SettingsProfileRoute) },
            onOpenSecurity = { navigator.navigate(AccountRoute) },
            modifier = modifier.padding(paddingValues),
        )
    }
}

/** The public profile part of Settings: the name, username, bio, and who can see the profile. */
@Serializable
object SettingsProfileRoute : SingleInstanceRoute {
    @Composable
    override fun Content(
        modifier: Modifier,
        paddingValues: PaddingValues,
    ) {
        val navigator = LocalNavigator.current
        val authState by koinInject<AuthRepository>().state.collectAsStateWithLifecycle()
        // A guest has no profile to edit: Settings is shown in its place, never the screen below.
        LaunchedEffect(authState) { if (authState == AuthState.SignedOut) navigator.fallBackTo(ProfileRoute) }
        ProfileSettingsScreen(
            onBackButtonPressed = { navigator.goBack() },
            onManageLists = { navigator.navigate(BottomBarRoute.LibraryRoute) },
            onViewProfile = { handle -> navigator.navigate(UserRoute(handle)) },
            modifier = modifier.padding(paddingValues),
        )
    }
}
