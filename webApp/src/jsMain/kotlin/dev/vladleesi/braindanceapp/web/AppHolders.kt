// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.system.LIGHT_THEME_KEY
import dev.vladleesi.braindanceapp.system.THEME_KEY
import dev.vladleesi.braindanceapp.system.ThemeMode
import dev.vladleesi.braindanceapp.ui.components.ProjectUrls
import dev.vladleesi.braindanceapp.ui.viewmodels.ProfileAccount
import dev.vladleesi.braindanceapp.ui.viewmodels.ProfileAccountViewModel
import kotlin.js.JsExport

/**
 * Whether someone is signed in, for the header and Profile. [name] is the account's name or first address as soon as
 * it is known. While it is being read without one, [resolving] is true and a placeholder shows instead of a guess.
 */
@JsExport
class SessionView internal constructor(
    val signedIn: Boolean,
    val name: String?,
    val resolving: Boolean,
)

/** Follows the session for the whole page: it restores it once, then names the signed-in account. */
@JsExport
class SessionHolder internal constructor(
    repository: AuthRepository,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("session") { ProfileAccountViewModel(repository) }
    private val view = DerivedView(viewModel.account.value, ::toView)

    val state: Observable<SessionView> = view.observable

    init {
        view.follow(viewModel.viewModelScope, viewModel.account)
    }

    internal fun dispose() = scope.dispose()

    private fun toView(account: ProfileAccount): SessionView =
        when (account) {
            ProfileAccount.Guest -> SessionView(signedIn = false, name = null, resolving = false)
            is ProfileAccount.SignedIn ->
                SessionView(
                    signedIn = true,
                    name = account.name,
                    resolving = account.resolving,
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
