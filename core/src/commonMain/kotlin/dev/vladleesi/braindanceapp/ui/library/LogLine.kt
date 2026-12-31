// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LogVerdict

/**
 * What a game's page says of its log: the first two that are filled in of the verdict, the hours, and the platform.
 * All are null when none is.
 */
data class LogLine(
    val verdict: LogVerdict? = null,
    val hours: String? = null,
    val platform: String? = null,
)
