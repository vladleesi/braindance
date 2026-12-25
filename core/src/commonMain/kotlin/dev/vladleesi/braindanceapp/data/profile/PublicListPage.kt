// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One page of a public list's games. The first page carries the [list]. */
@Serializable
data class PublicListPage(
    val list: PublicList? = null,
    val items: List<PublicGame>,
    val total: Long,
    @SerialName("next_cursor") val nextCursor: String?,
)
