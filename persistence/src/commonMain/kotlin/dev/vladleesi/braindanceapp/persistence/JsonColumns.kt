// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

// Helpers for TEXT columns that hold a JSON object. Any table can use them.

private val json = Json

internal val EMPTY_OBJECT = JsonObject(emptyMap())

/** The object in [text], or an empty one when the column is null or holds JSON that is not an object. */
internal fun parseObject(text: String?): JsonObject =
    text?.let { json.parseToJsonElement(it) as? JsonObject } ?: EMPTY_OBJECT

/** The object with null values removed and keys sorted, so equal objects compare equal as text. Empty becomes null. */
internal fun normalizedJson(value: JsonObject): String? {
    val kept =
        value
            .filterValues { it !is JsonNull }
            .entries
            .sortedBy { it.key }
            .associate { it.key to it.value }
    return if (kept.isEmpty()) null else JsonObject(kept).toString()
}

/** [text] parsed and normalized as [normalizedJson] does. */
internal fun normalizedJson(text: String?): String? = normalizedJson(parseObject(text))
