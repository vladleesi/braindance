// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.games.Cover
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A game's facts as library screens show them. Adult games have no cover. */
@Serializable
data class LibraryGame(
    @SerialName("igdb_game_id") val igdbGameId: Long? = null,
    val name: String,
    val cover: Cover? = null,
    val release: GameRelease? = null,
    val adult: Boolean,
)
