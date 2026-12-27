// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlinx.serialization.json.JsonElement

internal class RecordedAnswer(
    val status: Int,
    val headers: Map<String, String>,
    val body: JsonElement?,
)
