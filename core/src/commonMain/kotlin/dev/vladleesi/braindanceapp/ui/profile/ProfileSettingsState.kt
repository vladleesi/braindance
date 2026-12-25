// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.profile.OwnProfile

/** What Settings' Public profile part shows. */
sealed interface ProfileSettingsState {
    /** Nobody is signed in, or the session is not known yet. */
    data object Idle : ProfileSettingsState

    data object Loading : ProfileSettingsState

    data class Failed(
        val failure: LibraryReadFailure,
    ) : ProfileSettingsState

    /**
     * The settings as the backend has them ([saved]) and what the switches show now. A switch shows what the player
     * chose while it saves, and goes back when the save fails. [messages] says why one did. [account] changes whenever
     * another account is read, so a form can start over instead of keeping what was typed for the one before.
     */
    data class Ready(
        val saved: OwnProfile,
        val isPublic: Boolean,
        val showsGames: Boolean,
        val showsWishlist: Boolean,
        val saving: Set<ProfileSwitch>,
        val messages: Map<ProfileSwitch, ProfileSwitchMessage>,
        val form: FormSave,
        val account: Int = 0,
    ) : ProfileSettingsState
}
