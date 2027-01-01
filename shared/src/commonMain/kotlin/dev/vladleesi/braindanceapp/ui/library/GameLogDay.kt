// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

/** One date of the log as its field shows it: its name, the name of its Clear, and the day it holds. */
internal data class GameLogDay(
    val label: String,
    val clearLabel: String,
    val day: String?,
)
