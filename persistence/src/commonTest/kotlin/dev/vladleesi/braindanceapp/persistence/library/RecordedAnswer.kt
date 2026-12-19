// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import kotlinx.serialization.json.JsonElement

internal class RecordedAnswer(
    val status: Int,
    val headers: Map<String, String>,
    val body: JsonElement?,
)
