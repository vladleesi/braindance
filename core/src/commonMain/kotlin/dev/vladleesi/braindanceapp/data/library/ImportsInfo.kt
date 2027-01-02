// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

/**
 * What an import needs before a run. [now] is sent back unchanged as the import's start. [open] is false while imports
 * are switched off.
 */
@Serializable
class ImportsInfo(
    val now: String,
    val open: Boolean,
    val limits: ImportLimits,
    val sources: ImportSources,
    val recent: List<RecentImport> = emptyList(),
)
