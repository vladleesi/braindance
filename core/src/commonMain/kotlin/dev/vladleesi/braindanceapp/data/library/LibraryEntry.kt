// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LibraryEntry(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    val status: String? = null,
    val rating: String? = null,
    val hours: Double? = null,
    @SerialName("platform_id") val platformId: Int? = null,
    @SerialName("started_on") val startedOn: String? = null,
    @SerialName("finished_on") val finishedOn: String? = null,
    val notes: String? = null,
    @SerialName("owned_copy") val ownedCopy: OwnedCopy? = null,
    @SerialName("edition_id") val editionId: Long? = null,
    @SerialName("all_achievements") val allAchievements: Boolean? = null,
    val removed: Boolean,
    val version: Long,
    @SerialName("added_at") val addedAt: String,
    @SerialName("updated_at") val updatedAt: String,
)
