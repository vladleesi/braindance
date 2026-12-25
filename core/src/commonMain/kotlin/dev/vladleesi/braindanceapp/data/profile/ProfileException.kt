// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.profile

/** A failed profile request. */
class ProfileException(
    val problem: ProfileProblem,
    cause: Throwable? = null,
) : Exception("Profile request failed: $problem", cause)
