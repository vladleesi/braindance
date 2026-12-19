// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

@Serializable
data class NewList(
    val id: String,
    val name: String,
    val description: String? = null,
)
