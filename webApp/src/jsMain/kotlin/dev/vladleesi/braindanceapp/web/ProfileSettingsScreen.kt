// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileRules
import dev.vladleesi.braindanceapp.ui.profile.ProfileSettingsState
import dev.vladleesi.braindanceapp.ui.profile.ProfileSettingsViewModel
import dev.vladleesi.braindanceapp.ui.profile.ProfileSwitch
import kotlin.js.JsExport

/** Settings' Public profile part: the form and the three switches. It reads the player's own settings. */
@JsExport
class ProfileSettingsScreen internal constructor(
    profiles: ProfileRepository,
    auth: AuthRepository,
    analytics: Analytics,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("profile-settings") { ProfileSettingsViewModel(profiles, auth, analytics) }
    private val view = DerivedView(viewModel.state.value, ::ProfileSettingsView)

    val state: Observable<ProfileSettingsView> = view.observable

    init {
        viewModel.load()
        view.follow(viewModel.viewModelScope, viewModel.state)
    }

    /** Saves what the form holds, only the fields that changed. Nothing is sent when nothing did. */
    fun save(
        displayName: String,
        username: String,
        bio: String,
    ) {
        if (!scope.disposed) viewModel.save(displayName, username, bio)
    }

    /** Puts a failed or finished save away, such as when the person starts typing again. */
    fun clearSave() {
        if (!scope.disposed) viewModel.clearSave()
    }

    /** Whether the form's values differ from what is saved. */
    fun isChanged(
        displayName: String,
        username: String,
        bio: String,
    ): Boolean {
        val saved = (viewModel.state.value as? ProfileSettingsState.Ready)?.saved
        return saved != null && ProfileRules.isChanged(saved, displayName, username, bio)
    }

    /** Turns a switch on or off. It shows the new value at once and saves in the background. */
    fun setSwitch(
        switch: ProfileSwitchKey,
        on: Boolean,
    ) {
        if (!scope.disposed) viewModel.setSwitch(ProfileSwitch.valueOf(switch.name), on)
    }

    /** Takes back the message under a switch. */
    fun dismiss(switch: ProfileSwitchKey) {
        if (!scope.disposed) viewModel.dismiss(ProfileSwitch.valueOf(switch.name))
    }

    fun retry() {
        if (!scope.disposed) viewModel.retry()
    }

    fun dispose() = scope.dispose()
}
