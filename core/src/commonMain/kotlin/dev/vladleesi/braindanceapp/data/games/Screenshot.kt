// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.games

import kotlinx.serialization.Serializable

@Serializable
data class Screenshot(
    val animated: Boolean?,
    val id: Int?,
    val url: String?,
)
