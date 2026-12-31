// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class LibraryStanding(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    val status: String,
)
