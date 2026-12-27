// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.games.Cover
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@OptIn(ExperimentalSerializationApi::class)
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
    /** Whether the list shows on the owner's public profile. */
    @EncodeDefault
    @SerialName("public") val isPublic: Boolean = false,
)
