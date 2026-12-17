// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

@Serializable
data class SyncRequest(
    val changes: List<SyncChange>,
)
