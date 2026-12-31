// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

/** How the player has a game. [places] holds the stores or services that fit [kind]. */
@Serializable
data class OwnedCopy(
    val kind: String,
    val places: List<String>,
)
