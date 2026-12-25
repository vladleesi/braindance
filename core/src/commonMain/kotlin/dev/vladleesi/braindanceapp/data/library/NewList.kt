// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NewList(
    val id: String,
    val name: String,
    val description: String? = null,
    /** Shows the list on the public profile. Left out, it is private. */
    @SerialName("public") val isPublic: Boolean? = null,
)
