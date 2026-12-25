// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

/** Why Save did not save: a value for [field] was refused, or the request failed ([field] null). */
enum class ProfileFormProblem(
    val field: ProfileFormField?,
) {
    UsernameInvalid(ProfileFormField.Username),
    UsernameTaken(ProfileFormField.Username),

    /** The profile has no username yet, and the first change needs one. */
    UsernameRequired(ProfileFormField.Username),
    DisplayNameInvalid(ProfileFormField.DisplayName),
    BioInvalid(ProfileFormField.Bio),
    Hidden(null),
    TooManyRequests(null),

    /** The change did not reach the backend. The typed text stays, and Save tries again. */
    Network(null),
    Failed(null),
}
