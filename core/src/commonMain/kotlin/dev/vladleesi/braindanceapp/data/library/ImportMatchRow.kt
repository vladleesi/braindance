// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One row to find a game for: [igdbGameId], [title] or both, where the title only checks the ID. */
@Serializable
data class ImportMatchRow(
    @SerialName("igdb_game_id") val igdbGameId: Long? = null,
    val title: String? = null,
)
