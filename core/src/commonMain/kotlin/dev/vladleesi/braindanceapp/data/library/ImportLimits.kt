// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class ImportLimits(
    @SerialName("rows_per_request") val rowsPerRequest: Int,
    @SerialName("rows_per_day") val rowsPerDay: Int,
    @SerialName("imports_per_day") val importsPerDay: Int,
)
