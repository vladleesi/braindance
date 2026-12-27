// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** A game's facts as library screens show them. An adult game has no cover. */
data class LibraryGameFacts(
    val name: String,
    val coverUrl: String?,
    val release: ReleaseDate?,
    val adult: Boolean,
)
