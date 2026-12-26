// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.games

import kotlinx.serialization.Serializable

@Serializable
data class SimilarGame(
    val cover: Cover?,
    val id: Int?,
    val name: String?,
)
