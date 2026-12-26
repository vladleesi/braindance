// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One page of a public profile's lists. */
@Serializable
data class PublicListsPage(
    val items: List<PublicListCard>,
    val total: Long,
    @SerialName("next_cursor") val nextCursor: String?,
)
