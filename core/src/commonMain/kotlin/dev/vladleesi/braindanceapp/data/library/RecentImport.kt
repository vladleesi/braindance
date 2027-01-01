// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** An import the account made. [undoUntil] is null when it cannot be undone. */
@Serializable
data class RecentImport(
    val id: String,
    val source: String,
    @SerialName("created_at") val createdAt: String,
    val added: Int,
    val moved: Int,
    val updated: Int,
    @SerialName("undo_until") val undoUntil: String?,
    @SerialName("undo_started") val undoStarted: Boolean,
)
