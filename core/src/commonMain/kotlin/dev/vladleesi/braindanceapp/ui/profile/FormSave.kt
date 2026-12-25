// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.profile

/** Where saving the profile form stands. */
sealed interface FormSave {
    data object Idle : FormSave

    data object Saving : FormSave

    /** Saved. [count] grows with every save, so each one is announced once even when two follow each other. */
    data class Saved(
        val count: Int,
    ) : FormSave

    data class Failed(
        val problem: ProfileFormProblem,
    ) : FormSave
}
