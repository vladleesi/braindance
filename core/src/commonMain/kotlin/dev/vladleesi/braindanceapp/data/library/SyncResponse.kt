// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

@Serializable
data class SyncResponse(
    val results: List<SyncChangeResult>,
)
