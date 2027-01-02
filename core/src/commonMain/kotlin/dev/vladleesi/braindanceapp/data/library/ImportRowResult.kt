// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What became of one game. [status] is its status now, or null when it is not in the library. The answer has to name
 * it either way, so one without it reads as [STATUS_NOT_TOLD].
 */
@Serializable
class ImportRowResult(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    val result: String,
    val code: String? = null,
    val status: String? = STATUS_NOT_TOLD,
) {
    internal companion object {
        const val STATUS_NOT_TOLD = ""
    }
}
