// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import dev.vladleesi.braindanceapp.data.games.Cover
import dev.vladleesi.braindanceapp.data.library.GameRelease
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A game on a public profile: only its name, cover, release, and, on the Games tab, its status. */
@Serializable
data class PublicGame(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    val name: String,
    val status: String? = null,
    val cover: Cover? = null,
    val release: GameRelease? = null,
)
