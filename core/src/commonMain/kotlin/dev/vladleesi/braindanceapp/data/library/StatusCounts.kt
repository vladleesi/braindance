// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

@Serializable
data class StatusCounts(
    val total: Int,
    val playing: Int,
    val completed: Int,
    val backlog: Int,
    val paused: Int,
    val dropped: Int,
)
