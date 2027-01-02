// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One import's totals on the server, over all its requests. */
@Serializable
data class ImportRecord(
    val id: String,
    val source: String,
    @SerialName("created_at") val createdAt: String,
    val added: Int,
    val moved: Int,
    val updated: Int,
)
