// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.system.LIGHT_THEME_KEY
import dev.vladleesi.braindanceapp.system.THEME_KEY
import dev.vladleesi.braindanceapp.system.ThemeMode
import dev.vladleesi.braindanceapp.ui.components.ProjectUrls
import dev.vladleesi.braindanceapp.ui.viewmodels.ProfileAccount
import dev.vladleesi.braindanceapp.ui.viewmodels.ProfileAccountViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.js.JsExport

/**
 * Whether someone is signed in, for the header, its menu, and Profile. [label] is the account's display name, else its
 * first address, as soon as it is known, and [initial] is the one character that stands for it in the avatar. While
 * the label is being read without one, [resolving] is true and a placeholder shows instead of a guess. [signingOut]
 * is true from the moment Sign out starts until this browser is signed out.
 */
@JsExport
class SessionView internal constructor(
    val signedIn: Boolean,
    val label: String?,
    val initial: String?,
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
     * Signs out of this browser. Whatever the backend answers, this browser ends up signed out, because a session it
     * no longer knows or refuses is already over. It does nothing for a guest, before the session is read, once
     * disposed, or while a sign-out runs. The page stays where it is.
     */
    fun signOut() {
        if (scope.disposed || !view.value.signedIn || !signingOut.compareAndSet(expect = false, update = true)) return
        viewModel.viewModelScope.launch {
            try {
                repository.signOut()
            } catch (error: AuthException) {
                // A session the backend no longer knows is already over. Anything else it refused is left to expire.
                if (error.problem != AuthProblem.SessionEnded && error.problem != AuthProblem.NotFound) {
                    BLogger.debug(message = "Sign-out was refused: ${error.problem::class.simpleName}")
                }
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
                    initial = null,
                    resolving = false,
                    signingOut = inputs.signingOut,
                )
            is ProfileAccount.SignedIn ->
                SessionView(
                    signedIn = true,
                    label = account.name,
                    initial = initialOf(account.name),
                    resolving = account.resolving,
                    signingOut = inputs.signingOut,
                )
        }
}

@JsExport
enum class ThemeKind {
    Light,
    System,
    Dark,
}

/**
 * The chosen theme. [lightOverride] is true or false when the person chose one, and null to follow the device, which
 * the web app reads from `prefers-color-scheme`.
 */
@JsExport
class ThemeView internal constructor(
    val mode: ThemeKind,
    val lightOverride: Boolean?,
)

/** The theme choice, kept in `localStorage` under the key the page's startup script reads before it paints. */
@JsExport
class ThemeHolder internal constructor(
    private val storage: PreferenceStorage,
) {
    private val view = DerivedView(restore(), ::toView)

    val state: Observable<ThemeView> = view.observable

    fun choose(choice: ThemeKind) {
        val next = choice.toMode()
        storage.set(THEME_KEY, next.storedValue)
        view.publish(next)
    }

    private fun restore(): ThemeMode =
        ThemeMode.restore(
            stored = storage.get(THEME_KEY),
            legacyLight = storage.get(LIGHT_THEME_KEY)?.toBooleanStrictOrNull(),
        )

    private fun toView(mode: ThemeMode): ThemeView =
        ThemeView(
            mode =
                when (mode) {
                    ThemeMode.Light -> ThemeKind.Light
                    ThemeMode.System -> ThemeKind.System
                    ThemeMode.Dark -> ThemeKind.Dark
                },
            lightOverride = mode.lightOverride,
        )

    private fun ThemeKind.toMode(): ThemeMode =
        when (this) {
            ThemeKind.Light -> ThemeMode.Light
            ThemeKind.System -> ThemeMode.System
            ThemeKind.Dark -> ThemeMode.Dark
        }
}

/** The project's public addresses for the footer, Profile, and the account menu. */
@JsExport
class ProjectLinks internal constructor() {
    val repository: String = ProjectUrls.REPOSITORY
    val releaseNotes: String = ProjectUrls.RELEASES
    val discord: String = ProjectUrls.DISCORD
    val reddit: String = ProjectUrls.REDDIT
    val x: String = ProjectUrls.X
    val bluesky: String = ProjectUrls.BLUESKY
    val threads: String = ProjectUrls.THREADS
    val privacyPolicy: String = ProjectUrls.PRIVACY_POLICY
    val terms: String = ProjectUrls.TERMS
    val licenses: String = ProjectUrls.LICENSES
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
