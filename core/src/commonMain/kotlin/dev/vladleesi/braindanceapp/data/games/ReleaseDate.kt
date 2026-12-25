// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.games

import kotlinx.serialization.Serializable

@Serializable
data class ReleaseDate(
    val id: Int?,
    val human: String?,
)
