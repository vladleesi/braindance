// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class ImportLimits(
    @SerialName("rows_per_request") val rowsPerRequest: Int,
    @SerialName("rows_per_day") val rowsPerDay: Int,
    @SerialName("imports_per_day") val importsPerDay: Int,
    /** How many rows one request to find games takes, by ID and by title. Null on a server that cannot match. */
    @SerialName("match_ids_per_request") val matchIdsPerRequest: Int? = null,
    @SerialName("match_titles_per_request") val matchTitlesPerRequest: Int? = null,
) {
    /** Whether the server can find the games of a list. */
    val canMatch: Boolean get() = (matchIdsPerRequest ?: 0) > 0 && (matchTitlesPerRequest ?: 0) > 0
}
