// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Fields to set on an entry. A null property is left out of the request and keeps the stored value, and [JsonNull]
 * clears it. Creating an entry needs [status].
 */
@Serializable
class LibraryEntryChange(
    val status: JsonElement? = null,
    val rating: JsonElement? = null,
    val hours: JsonElement? = null,
    @SerialName("platform_id") val platformId: JsonElement? = null,
    @SerialName("started_on") val startedOn: JsonElement? = null,
    @SerialName("finished_on") val finishedOn: JsonElement? = null,
    val notes: JsonElement? = null,
    @SerialName("owned_copy") val ownedCopy: JsonElement? = null,
    @SerialName("edition_id") val editionId: JsonElement? = null,
    @SerialName("all_achievements") val allAchievements: JsonElement? = null,
)
