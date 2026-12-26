// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import dev.vladleesi.braindanceapp.data.games.Cover
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A public list with up to four covers of its first games that have one. */
@Serializable
data class PublicListCard(
    val id: String,
    val name: String,
    val description: String?,
    @SerialName("game_count") val gameCount: Int,
    @SerialName("updated_on") val updatedOn: String,
    val covers: List<Cover>,
)
