// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The parts of a game's log that its page shows without opening it. */
data class LogSummary(
    val rating: String?,
    val hours: Double?,
    val platformId: Int?,
)
