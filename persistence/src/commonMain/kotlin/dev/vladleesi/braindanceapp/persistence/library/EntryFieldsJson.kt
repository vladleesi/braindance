// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryEntry
import dev.vladleesi.braindanceapp.persistence.normalizedJson
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The keys of an entry's optional fields, as the API names them. */
internal val ENTRY_FIELD_KEYS = listOf("rating", "hours", "platform_id", "started_on", "finished_on", "notes")

/** The optional fields of a server entry, as normalized JSON text. */
internal fun LibraryEntry.fieldsJson(): String? =
    normalizedJson(
        JsonObject(
            buildMap<String, JsonElement> {
                rating?.let { put("rating", JsonPrimitive(it)) }
                hours?.let { put("hours", JsonPrimitive(it)) }
                platformId?.let { put("platform_id", JsonPrimitive(it)) }
                startedOn?.let { put("started_on", JsonPrimitive(it)) }
                finishedOn?.let { put("finished_on", JsonPrimitive(it)) }
                notes?.let { put("notes", JsonPrimitive(it)) }
            },
        ),
    )
