// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Fields to change on a list. A null property is left out and keeps the stored value, and [JsonNull] clears one. */
@Serializable
data class ListChange(
    val name: JsonElement? = null,
    val description: JsonElement? = null,
)
