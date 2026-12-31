// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One batch of an import. [importId] is the same for every batch, so that sending one again adds nothing twice.
 * [startedAt] is [ImportsInfo.now] of the moment the import started.
 */
@Serializable
class ImportRequest(
    @SerialName("import_id") val importId: String,
    @SerialName("started_at") val startedAt: String,
    val source: String,
    val mode: String,
    val games: List<ImportRow>,
)
