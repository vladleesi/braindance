// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GameStateEntry(
    val status: String? = null,
    @SerialName("added_at") val addedAt: String,
    val version: Long,
)
