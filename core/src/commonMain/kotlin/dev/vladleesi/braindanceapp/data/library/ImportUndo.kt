// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How far the undo of an import is, counted over all its requests. */
@Serializable
class ImportUndo(
    val done: Boolean,
    val undone: Int,
    val kept: Int,
    val remaining: Int,
    @SerialName("kept_games") val keptGames: List<KeptGame>,
)
