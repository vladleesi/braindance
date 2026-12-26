// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

/** A failed profile request. */
class ProfileException(
    val problem: ProfileProblem,
    cause: Throwable? = null,
) : Exception("Profile request failed: $problem", cause)
