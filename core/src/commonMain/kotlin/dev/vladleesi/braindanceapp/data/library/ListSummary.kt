// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** A list in the overview, with up to four covers of its first games. */
data class ListSummary(
    val id: String,
    val name: String,
    val description: String?,
    val gameCount: Int,
    val coverUrls: List<String>,
    /** Whether the list shows on the owner's public profile. */
    val isPublic: Boolean = false,
)
