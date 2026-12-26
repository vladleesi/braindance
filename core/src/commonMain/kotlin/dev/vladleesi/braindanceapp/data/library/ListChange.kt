// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Fields to change on a list. A null property is left out and keeps the stored value, and [JsonNull] clears one. */
@Serializable
data class ListChange(
    val name: JsonElement? = null,
    val description: JsonElement? = null,
    /** Shows or hides the list on the public profile. Left out, the stored value stays. */
    @SerialName("public") val isPublic: Boolean? = null,
)
