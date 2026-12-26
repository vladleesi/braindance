// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.games

import kotlinx.serialization.Serializable

@Serializable
data class TimeToBeat(
    val hastily: Long? = null,
    val normally: Long? = null,
    val completely: Long? = null,
    val count: Int,
)
