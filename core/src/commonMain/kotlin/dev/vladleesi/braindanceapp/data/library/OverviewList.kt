// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.models.games.Cover
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OverviewList(
    val id: String,
    val name: String,
    val description: String? = null,
    @SerialName("game_count") val gameCount: Int,
    val deleted: Boolean,
    val version: Long,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    /** Up to four covers of the list's first games that have one. */
    val covers: List<Cover>,
)
