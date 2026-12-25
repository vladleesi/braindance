// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ShelfPage(
    val items: List<ShelfItem>,
    val total: Long,
    @SerialName("next_cursor") val nextCursor: String? = null,
)
