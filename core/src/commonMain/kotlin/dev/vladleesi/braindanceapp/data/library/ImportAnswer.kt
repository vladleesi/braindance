// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class ImportAnswer(
    @SerialName("import") val record: ImportRecord,
    val results: List<ImportRowResult>,
)
