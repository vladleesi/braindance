// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.games

import kotlinx.serialization.Serializable

@Serializable
class GameRating(
    val score: Int,
    val count: Int? = null,
)
