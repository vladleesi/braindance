// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** An edition of a game as a log offers it. [year] is given when another edition has the same name. */
data class EditionOption(
    val id: Long,
    val name: String,
    val year: Int? = null,
)
