// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryEntry
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import dev.vladleesi.braindanceapp.persistence.normalizedJson
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Every field of a log cleared. */
@OptIn(ExperimentalSerializationApi::class)
internal val EMPTY_LOG =
    JsonObject(
        LibraryEntryChange
            .serializer()
            .descriptor
            .elementNames
            .filter { it != STATUS_FIELD }
            .associateWith { JsonNull },
    )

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
                ownedCopy?.let { put("owned_copy", Json.encodeToJsonElement(OwnedCopy.serializer(), it)) }
                editionId?.let { put("edition_id", JsonPrimitive(it)) }
                // The API has true or nothing.
                allAchievements?.takeIf { it }?.let { put("all_achievements", JsonPrimitive(it)) }
            },
        ),
    )
