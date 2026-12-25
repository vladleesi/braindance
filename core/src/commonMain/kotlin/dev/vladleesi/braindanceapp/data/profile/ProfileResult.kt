// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

/** The result of a profile request: its value, or the problem that stopped it. */
sealed interface ProfileResult<out T> {
    data class Done<T>(
        val value: T,
    ) : ProfileResult<T>

    data class Failed(
        val problem: ProfileProblem,
    ) : ProfileResult<Nothing>
}
