// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.games

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class SimilarGame(
    val cover: Cover?,
    val id: Int?,
    val name: String?,
    /** Whether the game's page has a picture at its top. Absent when the API does not know. */
    @SerialName("has_backdrop")
    val hasBackdrop: Boolean? = null,
    val status: String? = null,
)
