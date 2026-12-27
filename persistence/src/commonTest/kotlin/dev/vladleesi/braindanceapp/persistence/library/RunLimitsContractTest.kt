// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.SyncChange
import dev.vladleesi.braindanceapp.data.library.SyncRequest
import dev.vladleesi.braindanceapp.persistence.contractFile
import dev.vladleesi.braindanceapp.persistence.readTextFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The batch bounds of [RunLimits] stay within what one sync request may carry, as docs/openapi.json states it: the
 * changes' `maxItems` and the request body's `x-max-body-bytes`. A batch is measured change by change, so the request's
 * envelope and the `known` flags added when it is sent must fit in what the measured bytes leave free. A request the
 * server refuses as too large halves the batch, and a single change it refuses waits for its own backoff and is sent
 * again, so a change too large to fit a request alone would be refused forever.
 */
class RunLimitsContractTest {
    private val contract = Json.parseToJsonElement(readTextFile(contractFile())).jsonObject
    private val syncBody =
        contract
            .child("paths")
            .child("/v1/me/library/sync")
            .child("post")
            .child("requestBody")
    private val changes =
        syncBody
            .child("content")
            .child("application/json")
            .child("schema")
            .property("changes")

    /** The body limit of the sync operation: its requestBody's, else the document's, in bytes. */
    private val bodyLimit = (syncBody[BODY_LIMIT] ?: contract.getValue(BODY_LIMIT)).jsonPrimitive.long

    @Test
    fun aBatchHoldsNoMoreChangesThanTheContractAllows() {
        assertTrue(RunLimits().maxChanges <= changes.getValue("maxItems").jsonPrimitive.int)
    }

    @Test
    fun aFullBatchWithItsEnvelopeFitsTheSyncBodyLimit() {
        val limits = RunLimits()
        // What the engine measures is a change without `known`. What it sends is the request around the changes, with
        // `known` on each change that needs it, so the difference is the room the measurement leaves out.
        val measured = SyncChange(modifiedAt = "")
        val sent = measured.copy(known = true)
        val envelope =
            bytesOf(SyncRequest(List(limits.maxChanges) { sent })) - limits.maxChanges * bytesOf(measured)

        assertTrue(
            limits.maxBodyBytes + envelope <= bodyLimit,
            "${limits.maxBodyBytes} measured bytes and $envelope of envelope are more than $bodyLimit",
        )
    }

    @Test
    fun theLargestChangeTheContractAllowsFitsOneRequest() {
        val notesLength =
            changes
                .child("items")
                .property("fields")
                .property("notes")
                .getValue("maxLength")
        // One UTF-16 unit takes at most three bytes in UTF-8, as this character does.
        val notes = "一".repeat(notesLength.jsonPrimitive.int)
        val largest =
            SyncChange(
                kind = "entry",
                igdbGameId = MAX_GAME_ID,
                modifiedAt = "2026-12-17T23:59:59.999Z",
                fields =
                    buildJsonObject {
                        put("status", "completed")
                        put("rating", "not_for_me")
                        put("hours", MAX_HOURS)
                        put("platform_id", MAX_PLATFORM_ID)
                        put("started_on", "2026-12-17")
                        put("finished_on", "2026-12-17")
                        put("notes", notes)
                    },
                known = true,
            )

        val bytes = bytesOf(SyncRequest(listOf(largest)))

        assertTrue(bytes <= bodyLimit, "$bytes bytes are more than $bodyLimit")
    }

    /** The request as the engine and the app's client write it. */
    private fun bytesOf(request: SyncRequest): Int =
        wireJson.encodeToString(SyncRequest.serializer(), request).encodeToByteArray().size

    private fun bytesOf(change: SyncChange): Int =
        wireJson.encodeToString(SyncChange.serializer(), change).encodeToByteArray().size

    /** The object under [key], following a `$ref` to a component. */
    private fun JsonObject.child(key: String): JsonObject = resolve(getValue(key).jsonObject)

    private fun JsonObject.property(name: String): JsonObject = child("properties").child(name)

    private fun resolve(node: JsonObject): JsonObject {
        val ref = node[REF]?.jsonPrimitive?.content ?: return node
        return ref.removePrefix("#/").split('/').fold(contract) { parent, key -> parent.getValue(key).jsonObject }
    }

    private companion object {
        const val BODY_LIMIT = "x-max-body-bytes"
        const val REF = "\$ref"
        const val MAX_GAME_ID = 9_999_999_999L
        const val MAX_HOURS = 99999.9
        const val MAX_PLATFORM_ID = 1_000_000
        val wireJson = Json { explicitNulls = false }
    }
}
