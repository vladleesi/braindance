// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * docs/openapi.json stays usable by apps of the newest release published before this version, whose contract is
 * docs/openapi-released.json. Every change an installed app could trip over is a finding, and a finding passes only
 * when docs/openapi-accepted-changes.json records it with a reason.
 */
class ApiContractCompatibilityTest {
    private val working = File(System.getProperty("apiContractFile"))
    private val released = File(System.getProperty("apiReleasedContractFile"))
    private val accepted =
        Json
            .parseToJsonElement(
                File(System.getProperty("apiAcceptedChangesFile")).readText(),
            ).jsonObject
    private val changelog = File(System.getProperty("releaseNotesFile"))
    private val versionFile = File(System.getProperty("releaseVersionFile"))

    @Test
    fun theBaselineIsTheRecordedRelease() {
        val baseline = accepted.getValue("baseline").jsonObject
        assertEquals(
            baseline.getValue("sha256").jsonPrimitive.content,
            Contract.sha256(released),
            "docs/openapi-released.json is not the file of ${baseline.getValue("release").jsonPrimitive.content}",
        )
    }

    @Test
    fun theBaselineIsTheNewestEarlierRelease() {
        val version = Regex("""MARKETING_VERSION = (\S+)""").find(versionFile.readText())?.groupValues?.get(1)
        assertNotNull(version, "version.xcconfig has no MARKETING_VERSION.")
        val expected = newestEarlierRelease(changelog.readText(), version)
        assertNotNull(expected, "CHANGELOG.md lists no release published before $version.")
        assertEquals(
            expected,
            accepted
                .getValue("baseline")
                .jsonObject
                .getValue("release")
                .jsonPrimitive.content,
            "docs/openapi-released.json must be the contract of $expected, the newest release published before " +
                "$version. Run `git show $expected:docs/openapi.json > docs/openapi-released.json`, record " +
                "$expected and the file's SHA-256 in docs/openapi-accepted-changes.json, and remove the records " +
                "this test then reports as stale (docs/releases.md#version-changes).",
        )
    }

    @Test
    fun theNewestEarlierReleaseFollowsTheReleaseCycle() {
        // The changelog's headings, newest first, the version in version.xcconfig, and the expected baseline tag.
        val cases =
            listOf(
                Triple(listOf("Unreleased", "0.38.1 — 2026-12-08", "0.38.0 — 2026-12-08"), "0.39.0", "app-v0.38.1"),
                Triple(listOf("0.39.0 — 2026-12-10", "0.38.1 — 2026-12-08"), "0.39.0", "app-v0.38.1"),
                Triple(listOf("Unreleased", "0.39.0 — 2026-12-10"), "0.40.0", "app-v0.39.0"),
                Triple(listOf("Unreleased", "0.39.0 — 2026-12-10"), "0.39.1", "app-v0.39.0"),
                Triple(listOf("Unreleased", "0.39.1 — 2026-12-12", "0.39.0 — 2026-12-10"), "0.40.0", "app-v0.39.1"),
                Triple(listOf("Unreleased"), "0.1.0", null),
            )
        cases.forEach { (headings, version, expected) ->
            val text = headings.joinToString("\n\n") { "## $it\n\n### Added\n\n- A change." }
            assertEquals(expected, newestEarlierRelease(text, version), "$headings at $version")
        }
    }

    @Test
    fun onlyRecordedChangesBreakTheBaseline() {
        val findings = ContractCompatibility(read(released), read(working)).findings()
        val records = accepted.getValue("accepted").jsonArray.map { it.jsonObject }
        val ids = records.map { it.getValue("id").jsonPrimitive.content }
        val unrecorded = findings - ids.toSet()
        val stale = ids - findings.toSet()
        val withoutReason = records.filter { it["reason"]?.jsonPrimitive?.content.isNullOrBlank() }
        val message =
            buildString {
                if (unrecorded.isNotEmpty()) {
                    appendLine("Changes that can break an installed app. If one is intended, add it with a reason:")
                    unrecorded.forEach { appendLine("""    {"id": "$it", "reason": "…"}""") }
                }
                if (stale.isNotEmpty()) appendLine("Records without a finding, to remove: $stale")
                if (withoutReason.isNotEmpty()) appendLine("Records without a reason: $withoutReason")
                if (ids.size !=
                    ids.toSet().size
                ) {
                    appendLine("Repeated records: ${ids.groupingBy { it }.eachCount().filter { it.value > 1 }}")
                }
            }
        assertTrue(message.isEmpty(), message)
    }

    @Test
    fun theWorkingContractIsCompatibleWithItself() {
        val document = read(working)
        assertEquals(emptyList(), ContractCompatibility(document, document).findings())
    }

    /** The working contract stands in for a baseline that lists request body properties, as 0.39.0's does. */
    @Test
    fun requestBodyRulesApplyWhereTheBaselineListsProperties() {
        val document = read(working)
        val tokenRequest = arrayOf("components", "schemas", "TokenRequest")
        val refreshRequest = arrayOf("components", "schemas", "RefreshRequest")

        fun findings(
            vararg path: String,
            change: (JsonObject) -> JsonObject,
        ) = ContractCompatibility(document, document.edit(*path, change = change)).findings()

        assertEquals(
            listOf("request-required-added POST /v1/auth/{provider}/token /device_name"),
            findings(*tokenRequest) { schema ->
                val required = schema.getValue("required").jsonArray + JsonPrimitive("device_name")
                schema.with("required", JsonArray(required))
            },
        )
        assertEquals(
            listOf(
                "request-constraint-narrowed POST /v1/auth/logout /retry_attempt",
                "request-constraint-narrowed POST /v1/auth/refresh /retry_attempt",
            ),
            findings(*refreshRequest, "properties", "retry_attempt") { it.with("minimum", JsonPrimitive(2)) },
        )
        assertEquals(
            listOf("request-property-removed POST /v1/auth/{provider}/token /display_name"),
            findings(*tokenRequest, "properties") { JsonObject(it - "display_name") },
        )
    }

    @Test
    fun aLowerBodyLimitIsANarrowedRequest() {
        val document = read(working)
        val syncBody = arrayOf("paths", "/v1/me/library/sync", "post", "requestBody")
        val syncFinding = "request-constraint-narrowed POST /v1/me/library/sync $MAX_BODY_BYTES_KEY"
        val listsFinding = "request-constraint-narrowed POST /v1/me/lists $MAX_BODY_BYTES_KEY"

        fun withSyncLimit(bytes: Long) = document.edit(*syncBody) { it.with(MAX_BODY_BYTES_KEY, JsonPrimitive(bytes)) }

        // The working contract is the baseline: a sync limit of 256 KiB there, and any lower one is narrowed.
        assertEquals(listOf(syncFinding), ContractCompatibility(document, withSyncLimit(131_072)).findings())
        assertEquals(emptyList(), ContractCompatibility(document, withSyncLimit(524_288)).findings())
        val lowerRoot = ContractCompatibility(document, document.with(MAX_BODY_BYTES_KEY, JsonPrimitive(8_192)))
        val lowerRootFindings = lowerRoot.findings()
        assertTrue(listsFinding in lowerRootFindings, "$lowerRootFindings")
        assertTrue(syncFinding !in lowerRootFindings, "sync names its own limit: $lowerRootFindings")
        // A baseline that names no limit has nothing to narrow, as the released 1.2.0 contract.
        val unlimited = document.edit(*syncBody) { JsonObject(it - MAX_BODY_BYTES_KEY) }
        assertEquals(
            emptyList(),
            ContractCompatibility(JsonObject(unlimited - MAX_BODY_BYTES_KEY), document).findings(),
        )
    }

    private fun read(file: File) = Json.parseToJsonElement(file.readText()).jsonObject

    private fun JsonObject.with(
        key: String,
        value: JsonElement,
    ) = JsonObject(this + (key to value))

    /** This document with the object at [path] replaced by [change] of it, rebuilding the objects around it. */
    private fun JsonObject.edit(
        vararg path: String,
        change: (JsonObject) -> JsonObject,
    ): JsonObject =
        if (path.isEmpty()) {
            change(this)
        } else {
            with(path.first(), getValue(path.first()).jsonObject.edit(*path.drop(1).toTypedArray(), change = change))
        }
}

/**
 * The newest release in [changelog] other than [version], as its tag, or null when there is none. The changelog lists
 * dated releases newest first, below an Unreleased section, and the current version may already be among them.
 */
internal fun newestEarlierRelease(
    changelog: String,
    version: String,
): String? =
    Regex("""^## (\d+\.\d+\.\d+) — \d{4}-\d{2}-\d{2}$""", RegexOption.MULTILINE)
        .findAll(changelog)
        .map { it.groupValues[1] }
        .firstOrNull { it != version }
        ?.let { "app-v$it" }

/**
 * The changes from [old] to [new] that could break an app built against [old]. It reads both documents as plain JSON,
 * since the baseline may predate what [Contract] requires. Each finding's id is its rule, method, path, status where it
 * applies, and a pointer: `/name` for a property and `/[]` for array items.
 */
class ContractCompatibility(
    private val old: JsonObject,
    private val new: JsonObject,
) {
    private val findings = mutableSetOf<String>()

    fun findings(): List<String> {
        findings.clear()
        val newPaths = new.objectAt("paths")
        old.objectAt("paths").forEach { (path, item) ->
            item.jsonObject.filterKeys { it in METHODS }.forEach { (method, operation) ->
                val newOperation = newPaths[path]?.jsonObject?.get(method)?.jsonObject
                val at = Operation(method.uppercase(), path)
                if (newOperation == null) {
                    add("operation-removed", at)
                } else {
                    operation(at, operation.jsonObject, newOperation)
                }
            }
        }
        return findings.sorted()
    }

    private fun operation(
        at: Operation,
        before: JsonObject,
        after: JsonObject,
    ) {
        if (before["security"]?.jsonArray.isNullOrEmpty() && !after["security"]?.jsonArray.isNullOrEmpty()) {
            add("security-added", at)
        }
        parameters(at, before, after)
        bodyLimit(at, before, after)
        val oldBody = before["requestBody"]?.jsonObject
        val newBody = after["requestBody"]?.jsonObject
        when {
            oldBody != null && newBody == null -> add("request-type-changed", at, pointer = "body")
            oldBody == null && newBody?.get("required")?.jsonPrimitive?.booleanOrNull == true ->
                add("request-required-added", at, pointer = "body")
            oldBody != null && newBody != null -> {
                val oldSchema = mediaSchema(oldBody)
                val newSchema = mediaSchema(newBody)
                if (oldSchema != null && newSchema != null) request(at, oldSchema, newSchema, "", emptySet())
            }
        }
        val newResponses = after.objectAt("responses")
        for ((status, response) in before.objectAt("responses").filterKeys { it != DEFAULT }) {
            val newResponse = newResponses[status]?.jsonObject
            val atStatus = at.copy(status = status)
            val oldSchema = mediaSchema(resolveResponse(old, response.jsonObject))
            val newSchema = newResponse?.let { mediaSchema(resolveResponse(new, it)) }
            when {
                newResponse == null -> add("response-status-removed", atStatus)
                oldSchema == null -> Unit
                newSchema == null -> add("response-type-changed", atStatus)
                else -> response(atStatus, oldSchema, newSchema, "", emptySet())
            }
        }
    }

    /** A lower limit refuses a body an installed app could send. A baseline that names none has nothing to narrow. */
    private fun bodyLimit(
        at: Operation,
        before: JsonObject,
        after: JsonObject,
    ) {
        val oldLimit = bodyLimitOf(old, before)
        val newLimit = bodyLimitOf(new, after)
        if (oldLimit != null && newLimit != null && newLimit < oldLimit) {
            add("request-constraint-narrowed", at, pointer = MAX_BODY_BYTES_KEY)
        }
    }

    /** The limit [operation]'s requestBody sets, else [document]'s, in bytes. */
    private fun bodyLimitOf(
        document: JsonObject,
        operation: JsonObject,
    ): Long? =
        (operation["requestBody"]?.jsonObject?.get(MAX_BODY_BYTES_KEY) ?: document[MAX_BODY_BYTES_KEY])
            ?.jsonPrimitive
            ?.content
            ?.toLong()

    private fun parameters(
        at: Operation,
        before: JsonObject,
        after: JsonObject,
    ) {
        val oldParameters = parameterList(old, before)
        val newParameters = parameterList(new, after)
        for ((key, parameter) in oldParameters) {
            val pointer = key.pointer()
            val newParameter = newParameters[key]
            if (newParameter == null) {
                add("request-parameter-removed", at, pointer = pointer)
                continue
            }
            val madeRequired = !parameter.required() && newParameter.required()
            if (madeRequired) add("request-parameter-required", at, pointer = pointer)
            request(at, parameter.objectAt("schema"), newParameter.objectAt("schema"), pointer, emptySet())
        }
        // A new path parameter is no new demand: the path template already asks for its value.
        for ((key, parameter) in newParameters - oldParameters.keys) {
            val required = key.first == "query" && parameter.required()
            if (required) add("request-parameter-required", at, pointer = key.pointer())
        }
    }

    /** What an old app sends must still be accepted. */
    @Suppress("CyclomaticComplexMethod")
    private fun request(
        at: Operation,
        beforeSchema: JsonObject,
        afterSchema: JsonObject,
        pointer: String,
        seen: Set<Pair<String?, String?>>,
    ) {
        val pair = refName(beforeSchema) to refName(afterSchema)
        if (pair.first != null && pair in seen) return
        if ("oneOf" in beforeSchema ||
            "oneOf" in afterSchema
        ) {
            throw UnsupportedContractFeature(pointer, "oneOf in a request")
        }
        val before = resolve(old, beforeSchema)
        val after = resolve(new, afterSchema)
        val oldTypes = types(before)
        val newTypes = types(after)
        if (oldTypes != null &&
            newTypes != null &&
            !newTypes.containsAll(oldTypes)
        ) {
            add("request-type-changed", at, pointer = pointer)
        }
        val oldValues = values(before)
        val newValues = values(after)
        if (newValues != null && (oldValues == null || !newValues.containsAll(oldValues))) {
            add("request-enum-value-removed", at, pointer = pointer)
        }
        if (narrowed(before, after)) add("request-constraint-narrowed", at, pointer = pointer)
        val oldProperties = before["properties"]?.jsonObject
        val newProperties = after["properties"]?.jsonObject.orEmpty()
        // A baseline body that lists no properties never described what may be sent, so there is nothing to compare.
        if (oldProperties != null) {
            oldProperties.keys
                .filter {
                    it !in newProperties
                }.forEach { add("request-property-removed", at, pointer = "$pointer/$it") }
            (names(after, "required") - names(before, "required")).forEach {
                add("request-required-added", at, pointer = "$pointer/$it")
            }
            val oldDependents = before["dependentRequired"]?.jsonObject.orEmpty()
            after["dependentRequired"]?.jsonObject.orEmpty().forEach { (name, needed) ->
                val added = names(needed) - oldDependents[name]?.let(::names).orEmpty()
                if (added.isNotEmpty()) add("request-required-added", at, pointer = "$pointer/$name")
            }
            oldProperties.filterKeys { it in newProperties }.forEach { (name, property) ->
                request(at, property.jsonObject, newProperties.getValue(name).jsonObject, "$pointer/$name", seen + pair)
            }
        }
        val oldItems = before["items"]?.jsonObject
        val newItems = after["items"]?.jsonObject
        if (oldItems != null && newItems != null) request(at, oldItems, newItems, "$pointer/[]", seen + pair)
    }

    /** What a new API sends must still be readable by an old app. */
    private fun response(
        at: Operation,
        beforeSchema: JsonObject,
        afterSchema: JsonObject,
        pointer: String,
        seen: Set<Pair<String?, String?>>,
    ) {
        val oldBranches = branches(beforeSchema)
        val newBranches = branches(afterSchema)
        if (oldBranches.size > 1 || newBranches.size > 1) {
            val byName =
                oldBranches.associateBy {
                    refName(it)
                        ?: throw UnsupportedContractFeature(pointer, "an unnamed oneOf branch")
                }
            newBranches.forEach { branch ->
                val name = refName(branch) ?: throw UnsupportedContractFeature(pointer, "an unnamed oneOf branch")
                val match = byName[name]
                if (match ==
                    null
                ) {
                    add("response-type-widened", at, pointer = pointer)
                } else {
                    response(at, match, branch, pointer, seen)
                }
            }
            return
        }
        val pair = refName(beforeSchema) to refName(afterSchema)
        if (pair.first != null && pair in seen) return
        val before = resolve(old, beforeSchema)
        val after = resolve(new, afterSchema)
        val oldTypes = types(before)
        val newTypes = types(after)
        if (oldTypes != null && newTypes != null) {
            val added = newTypes - oldTypes
            when {
                added.isEmpty() -> Unit
                oldTypes.any { it in newTypes } -> add("response-type-widened", at, pointer = pointer)
                else -> return add("response-type-changed", at, pointer = pointer)
            }
        }
        val oldClosed = before["enum"]?.jsonArray?.toSet()
        if (oldClosed != null && (after["enum"]?.jsonArray?.toSet()?.let { !oldClosed.containsAll(it) } ?: true)) {
            add("response-enum-value-added", at, pointer = pointer)
        }
        val oldProperties = before["properties"]?.jsonObject.orEmpty()
        val newProperties = after["properties"]?.jsonObject.orEmpty()
        oldProperties.keys
            .filter {
                it !in newProperties
            }.forEach { add("response-property-removed", at, pointer = "$pointer/$it") }
        // A removed property is already one finding.
        (names(before, "required") - names(after, "required")).filter { it in newProperties }.forEach {
            add("response-required-removed", at, pointer = "$pointer/$it")
        }
        oldProperties.filterKeys { it in newProperties }.forEach { (name, property) ->
            response(at, property.jsonObject, newProperties.getValue(name).jsonObject, "$pointer/$name", seen + pair)
        }
        val oldItems = before["items"]?.jsonObject
        val newItems = after["items"]?.jsonObject
        if (oldItems != null && newItems != null) response(at, oldItems, newItems, "$pointer/[]", seen + pair)
    }

    /** Whether [after] refuses a value [before] accepted: a raised minimum, a lowered maximum, or a new pattern. */
    private fun narrowed(
        before: JsonObject,
        after: JsonObject,
    ): Boolean {
        fun bound(
            schema: JsonObject,
            keyword: String,
        ) = schema[keyword]?.jsonPrimitive?.content?.toBigDecimal()
        val lower =
            listOf("minimum", "minLength").any { keyword ->
                val newBound = bound(after, keyword)
                newBound != null && bound(before, keyword)?.let { newBound > it } ?: true
            }
        val upper =
            listOf("maximum", "maxLength", "maxItems").any { keyword ->
                val newBound = bound(after, keyword)
                newBound != null && bound(before, keyword)?.let { newBound < it } ?: true
            }
        val pattern = after["pattern"]?.let { it != before["pattern"] } ?: false
        return lower || upper || pattern
    }

    private fun add(
        rule: String,
        at: Operation,
        pointer: String = "",
    ) {
        findings += listOfNotNull(rule, at.method, at.path, at.status, pointer.ifEmpty { null }).joinToString(" ")
    }

    private data class Operation(
        val method: String,
        val path: String,
        val status: String? = null,
    )

    private fun parameterList(
        document: JsonObject,
        operation: JsonObject,
    ): Map<Pair<String, String>, JsonObject> =
        operation["parameters"]?.jsonArray.orEmpty().associate { element ->
            val parameter = resolveComponent(document, element.jsonObject, "parameters")
            (parameter.getValue("in").jsonPrimitive.content to parameter.getValue("name").jsonPrimitive.content) to
                parameter
        }

    private fun resolveResponse(
        document: JsonObject,
        response: JsonObject,
    ) = resolveComponent(document, response, "responses")

    private fun resolveComponent(
        document: JsonObject,
        element: JsonObject,
        kind: String,
    ): JsonObject {
        val ref = element[REF_KEY]?.jsonPrimitive?.content ?: return element
        return document.objectAt("components").objectAt(kind).objectAt(ref.removePrefix("#/components/$kind/"))
    }

    private fun resolve(
        document: JsonObject,
        schema: JsonObject,
    ): JsonObject {
        val ref = schema[REF_KEY]?.jsonPrimitive?.content ?: return schema
        return resolve(
            document,
            document.objectAt("components").objectAt("schemas").objectAt(ref.removePrefix(SCHEMA_REF_PREFIX)),
        )
    }

    private fun mediaSchema(element: JsonObject): JsonObject? =
        element["content"]
            ?.jsonObject
            ?.get("application/json")
            ?.jsonObject
            ?.get("schema")
            ?.jsonObject

    private fun branches(schema: JsonObject): List<JsonObject> =
        schema["oneOf"]?.jsonArray?.map { it.jsonObject } ?: listOf(schema)

    private fun refName(schema: JsonObject): String? = schema[REF_KEY]?.jsonPrimitive?.content

    private fun types(schema: JsonObject): Set<String>? =
        when (val type = schema["type"]) {
            null -> null
            is JsonArray -> type.map { it.jsonPrimitive.content }.toSet()
            else -> setOf(type.jsonPrimitive.content)
        }

    /** The values a closed or open list allows, or null when the schema has neither. */
    private fun values(schema: JsonObject): Set<JsonElement>? =
        (schema["enum"] ?: schema[EXTENSIBLE_ENUM])?.jsonArray?.toSet()

    private fun names(
        schema: JsonObject,
        keyword: String,
    ): Set<String> = schema[keyword]?.let(::names).orEmpty()

    private fun names(list: JsonElement): Set<String> = list.jsonArray.map { it.jsonPrimitive.content }.toSet()

    private fun Pair<String, String>.pointer() = if (first == "path") "{$second}" else "?$second"

    private fun JsonObject.required() = (this["required"] as? JsonPrimitive)?.booleanOrNull == true

    private fun JsonObject.objectAt(key: String): JsonObject = getValue(key).jsonObject

    private companion object {
        const val DEFAULT = "default"
        const val REF_KEY = "\$ref"
        val METHODS = setOf("get", "put", "post", "delete", "patch")
    }
}
