// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.Serializable

/** Rows whose games the server is asked to find, at most as many as [ImportLimits] says. */
@Serializable
class ImportMatchRequest(
    val rows: List<ImportMatchRow>,
)
