// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.ui.profile.FormSave
import dev.vladleesi.braindanceapp.ui.profile.ProfileFormField
import dev.vladleesi.braindanceapp.ui.profile.ProfileFormProblem
import dev.vladleesi.braindanceapp.ui.profile.ProfileSettingsState
import dev.vladleesi.braindanceapp.ui.profile.ProfileSwitch
import dev.vladleesi.braindanceapp.ui.profile.ProfileSwitchMessage
import kotlin.js.JsExport

/** What Settings' Public profile part is doing. */
@JsExport
enum class ProfileSettingsPhase {
    /** Nobody is signed in, or the session is not known yet. */
    Idle,
    Loading,
    Failed,
    Ready,
}

/** The three switches that say who can see the profile. */
@JsExport
enum class ProfileSwitchKey {
    Public,
    Games,
    Wishlist,
}

/** What a switch that did not save says under itself. */
@JsExport
enum class SwitchMessageKey {
    UsernameRequired,
    Hidden,
    TooManyRequests,
    Failed,
}

/** A field of the profile form. */
@JsExport
enum class FormFieldKey {
    DisplayName,
    Username,
    Bio,
}

/** Why Save did not save. [FormProblemView.field] says where it shows, when it belongs to one field. */
@JsExport
enum class FormProblemKey {
    UsernameInvalid,
    UsernameTaken,
    UsernameRequired,
    DisplayNameInvalid,
    BioInvalid,
    Hidden,
    TooManyRequests,
    Network,
    Failed,
}

/** A form problem with the field it belongs to, or null for one about the request. */
@JsExport
class FormProblemView internal constructor(
    val problem: FormProblemKey,
    val field: FormFieldKey?,
)

/** Where saving the form stands. */
@JsExport
enum class FormSaveKind {
    Idle,
    Saving,
    Saved,
    Failed,
}

/** A switch with whether it is on, whether it is saving, and what it says when it did not save. */
@JsExport
class SwitchView internal constructor(
    val on: Boolean,
    val saving: Boolean,
    val message: SwitchMessageKey?,
)

/**
 * The public profile settings. [displayName], [handle], and [bio] are what is saved, for the form to start from and
 * Discard to return to. [saveCount] grows with every save, so each is announced once.
 */
@JsExport
class ProfileSettingsView internal constructor(
    state: ProfileSettingsState,
) {
    private val ready = state as? ProfileSettingsState.Ready

    val phase: ProfileSettingsPhase =
        when (state) {
            ProfileSettingsState.Idle -> ProfileSettingsPhase.Idle
            ProfileSettingsState.Loading -> ProfileSettingsPhase.Loading
            is ProfileSettingsState.Failed -> ProfileSettingsPhase.Failed
            is ProfileSettingsState.Ready -> ProfileSettingsPhase.Ready
        }
    val error: ErrorKind? = (state as? ProfileSettingsState.Failed)?.failure?.toErrorKind()
    val displayName: String = ready?.saved?.displayName.orEmpty()
    val handle: String = ready?.saved?.handle.orEmpty()
    val bio: String = ready?.saved?.bio.orEmpty()

    /** True when moderation hid the profile: it cannot be turned on. */
    val hidden: Boolean = ready?.saved?.isHidden == true
    val publicProfile: SwitchView = switchOf(ProfileSwitch.Public, ready?.isPublic)
    val games: SwitchView = switchOf(ProfileSwitch.Games, ready?.showsGames)
    val wishlist: SwitchView = switchOf(ProfileSwitch.Wishlist, ready?.showsWishlist)
    val save: FormSaveKind =
        when (ready?.form) {
            null, FormSave.Idle -> FormSaveKind.Idle
            FormSave.Saving -> FormSaveKind.Saving
            is FormSave.Saved -> FormSaveKind.Saved
            is FormSave.Failed -> FormSaveKind.Failed
        }
    val saveCount: Int = (ready?.form as? FormSave.Saved)?.count ?: 0

    /** Changes when another account is read: a form keyed by it starts over, with nothing typed for the one before. */
    val account: Int = ready?.account ?: 0
    val problem: FormProblemView? =
        (ready?.form as? FormSave.Failed)?.problem?.let { FormProblemView(it.toKey(), it.field?.toKey()) }

    private fun switchOf(
        switch: ProfileSwitch,
        on: Boolean?,
    ) = SwitchView(on == true, ready?.saving?.contains(switch) == true, ready?.messages?.get(switch)?.toKey())
}

private fun ProfileFormProblem.toKey() = FormProblemKey.valueOf(name)

private fun ProfileFormField.toKey() = FormFieldKey.valueOf(name)

private fun ProfileSwitchMessage.toKey() = SwitchMessageKey.valueOf(name)
