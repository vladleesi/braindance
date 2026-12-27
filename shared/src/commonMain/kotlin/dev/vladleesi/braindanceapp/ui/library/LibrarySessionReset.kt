// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.navigation.NavigationState
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private fun NavKey.isLibraryScreen() = this is BottomBarRoute.LibraryRoute || this is LibraryListRoute

/**
 * Drops what the Library's screens saved, for the screens that are away, whenever the session ends or another account
 * signs in (C3-15, K12): an away screen cannot clear its own search, sort, scroll and drafts, and its saved state would
 * otherwise reach the next session, in memory and in the saved-instance bundle. A screen that is showing when the
 * session ends is dropped as soon as it is away, for example when Sign in opens over it, and once more when the next
 * account has signed in. Knowing the account is not a reason to drop anything, so a screen restored after the process
 * died keeps its state while the same session continues. Compose it where it is always composed, such as the app's
 * root.
 */
@Composable
internal fun ForgetLibraryScreensOnSignOut(
    account: StateFlow<AuthState>,
    navigation: NavigationState,
) {
    LaunchedEffect(account, navigation) {
        var signedIn: String? = null

        // Set when a session ended or changed, until the account that follows has signed in.
        var pending = false
        val forget = { navigation.forgetSavedState(NavKey::isLibraryScreen) }
        launch { snapshotFlow { navigation.showingRoute }.collect { if (pending) forget() } }
        account.collect { state ->
            when (state) {
                AuthState.Unknown -> Unit
                AuthState.SignedOut -> {
                    signedIn = null
                    pending = true
                    forget()
                }
                is AuthState.SignedIn -> {
                    if (signedIn != null && signedIn != state.userId) pending = true
                    if (pending) forget()
                    pending = false
                    signedIn = state.userId
                }
            }
        }
    }
}
