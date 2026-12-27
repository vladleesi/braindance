// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.common.ProjectUrls
import dev.vladleesi.braindanceapp.ui.profile.OwnProfileViewModel
import dev.vladleesi.braindanceapp.ui.profile.ProfileAccount
import dev.vladleesi.braindanceapp.ui.profile.ProfileAccountViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.js.JsExport

/**
 * Whether someone is signed in, for the header, its menu, and Profile. [label] is the profile's display name, else its
 * username, else the account's first address, as soon as it is known, and never the name the person signed up with.
 * While the label is being read without one, [resolving] is true and a placeholder shows instead of a guess. [email]
 * is the first address shown under the label, null for a guest, until the account is read, and when it would repeat
 * the label. [signingOut] is true from the moment Sign out starts until
 * this browser is signed out.
 */
@JsExport
class SessionView internal constructor(
    val signedIn: Boolean,
    val label: String?,
    val email: String?,
    val resolving: Boolean,
    val signingOut: Boolean,
)

/** What the session view is made of: who the profile card names, and whether Sign out is running. */
private data class SessionInputs(
    val account: ProfileAccount,
    val signingOut: Boolean,
)

/** Follows the session for the whole page: it restores it once, names the signed-in account, and ends the session. */
@JsExport
class SessionHolder internal constructor(
    private val repository: AuthRepository,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("session") { ProfileAccountViewModel(repository) }
    private val signingOut = MutableStateFlow(false)
    private val view = DerivedView(SessionInputs(viewModel.account.value, signingOut = false), ::toView)

    val state: Observable<SessionView> = view.observable

    init {
        view.follow(
            viewModel.viewModelScope,
            combine(viewModel.account, signingOut, ::SessionInputs),
        )
    }

    /**
     * Signs out of this browser at once: the session ends here without waiting for the backend, which is told in the
     * background, so the header, the menu and every other view show a guest as soon as this returns. It does nothing
     * for a guest, before the session is read, once disposed, or while a sign-out runs. The page stays where it is.
     */
    fun signOut() {
        if (scope.disposed || !view.value.signedIn || !signingOut.compareAndSet(expect = false, update = true)) return
        viewModel.viewModelScope.launch {
            try {
                repository.signOut()
            } finally {
                // The view says signed out before it says the sign-out is over, so nobody sees the old account again.
                combine(viewModel.account, repository.state) { account, state ->
                    (account is ProfileAccount.SignedIn) == (state is AuthState.SignedIn)
                }.first { agree -> agree }
                signingOut.value = false
            }
        }
    }

    internal fun dispose() = scope.dispose()

    private fun toView(inputs: SessionInputs): SessionView =
        when (val account = inputs.account) {
            ProfileAccount.Guest ->
                SessionView(
                    signedIn = false,
                    label = null,
                    email = null,
                    resolving = false,
                    signingOut = inputs.signingOut,
                )
            is ProfileAccount.SignedIn ->
                SessionView(
                    signedIn = true,
                    label = account.name,
                    email = account.email,
                    resolving = account.resolving,
                    signingOut = inputs.signingOut,
                )
        }
}

/**
 * Where the profile row goes: the player's own page once they have a username, and Settings' Public profile part
 * until then. [refresh] reads the username, which the account menu and Settings do when they open.
 */
@JsExport
class OwnProfileLink internal constructor(
    private val scope: HolderScope,
    private val viewModel: OwnProfileViewModel,
) {
    private val view = DerivedView<String?, String?>(viewModel.handle.value.toProfilePath()) { path -> path }

    /** The path, or null until the username is known: use the Public profile part then. */
    val state: Observable<String?> = view.observable

    init {
        view.follow(viewModel.viewModelScope, viewModel.handle.map { it.toProfilePath() })
    }

    fun refresh() {
        if (!scope.disposed) viewModel.refresh()
    }

    internal fun dispose() = scope.dispose()
}

private fun String?.toProfilePath(): String? = this?.let { AppPage.User(it).toWebPath() }

/** The project's public addresses for the footer, Profile, the account menu, and the About pages. */
@JsExport
class ProjectLinks internal constructor() {
    val repository: String = ProjectUrls.REPOSITORY
    val developerGithub: String = ProjectUrls.DEVELOPER_GITHUB
    val releaseNotes: String = ProjectUrls.RELEASES
    val discord: String = ProjectUrls.DISCORD
    val youtube: String = ProjectUrls.YOUTUBE
    val reddit: String = ProjectUrls.REDDIT
    val x: String = ProjectUrls.X
    val bluesky: String = ProjectUrls.BLUESKY
    val threads: String = ProjectUrls.THREADS
    val privacyPolicy: String = ProjectUrls.PRIVACY_POLICY
    val terms: String = ProjectUrls.TERMS
    val licenses: String = ProjectUrls.LICENSES
    val thirdPartyNotices: String = ProjectUrls.THIRD_PARTY_NOTICES
    val igdb: String = ProjectUrls.IGDB
    val gamerPower: String = ProjectUrls.GAMERPOWER
    val supportEmail: String = ProjectUrls.SUPPORT_EMAIL

    /** The one `mailto:` link the app has. */
    val supportMail: String = ProjectUrls.SUPPORT_MAIL
}

/** This build: its version, and on staging the commit it comes from. */
@JsExport
class BuildInfo internal constructor(
    val version: String,
    val staging: Boolean,
    val sourceCommit: String?,
)
