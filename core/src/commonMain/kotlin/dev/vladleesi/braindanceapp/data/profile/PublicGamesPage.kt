// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One page of a public profile's games or wishlist. [total] counts every match. */
@Serializable
data class PublicGamesPage(
    val items: List<PublicGame>,
    val total: Long,
    @SerialName("next_cursor") val nextCursor: String?,
)
