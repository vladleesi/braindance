// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** A list as its page shows it. */
data class ListHeader(
    val id: String,
    val name: String,
    val description: String?,
    val gameCount: Int,
)
