// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A public list as its page shows it. [updatedOn] is a UTC date, `YYYY-MM-DD`. [shortId] is the first 8 characters of
 * [id], which the API gives on the first page when no other public list of the player starts with them.
 */
@Serializable
data class PublicList(
    val id: String,
    val name: String,
    val description: String?,
    @SerialName("game_count") val gameCount: Int,
    @SerialName("updated_on") val updatedOn: String,
    @SerialName("short_id") val shortId: String? = null,
)
