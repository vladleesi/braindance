// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import kotlinx.datetime.LocalDate

/**
 * A signed-in device. A null [name] is an unknown device. [lastActiveOn] is set only when the device is not
 * [activeNow] and was used at some time, so a row says "Active now" or the day, never both.
 */
data class AccountDeviceRow(
    val id: String,
    val name: String?,
    val current: Boolean,
    val activeNow: Boolean,
    val lastActiveOn: LocalDate?,
)
