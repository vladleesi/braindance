// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** A list as its page shows it. */
data class ListHeader(
    val id: String,
    val name: String,
    val description: String?,
    val gameCount: Int,
    /** Whether the list shows on the owner's public profile. */
    val isPublic: Boolean = false,
)
