// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

/** A release date and what it means: [precision] is `day`, `month`, `quarter`, or `year`. [date] starts the period. */
@Serializable
data class GameRelease(
    val date: String,
    val precision: String,
)
