// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlinx.serialization.json.JsonElement

@Suppress("LongParameterList")
internal class RecordedRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val contentType: String?,
    val body: JsonElement?,
    val bodySummary: RecordedBodySummary?,
)
