// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.math.BigDecimal
import java.security.MessageDigest

// The API contract (docs/openapi.json) as tests read it, without an OpenAPI or JSON Schema library. It understands
// only the parts of OpenAPI 3.1 the contract uses and refuses everything else when the document loads, so a keyword
// these checks would skip fails instead of passing unchecked. The backend's tests keep a copy of this file with its
// own package. Change both together.

/** The document uses something these checks do not implement. [pointer] is its JSON pointer. */
class UnsupportedContractFeature(
    pointer: String,
    problem: String,
) : IllegalArgumentException("$problem at $pointer")

/** Who sends the JSON being checked. */
enum class ContractMode {
    /** The API: properties the contract does not list are allowed, because clients ignore them. */
    PROVIDER,

    /** A client: every property and query parameter it sends must be declared, and required parameters present. */
    CONSUMER,
}

/** One broken rule: [pointer] locates the value, [rule] is the keyword or check, [detail] says what was wrong. */
data class ContractViolation(
    val pointer: String,
    val rule: String,
    val detail: String,
) {
    override fun toString() = "${pointer.ifEmpty { "/" }}: $rule: $detail"
}

class ContractParameter(
    val name: String,
    val location: String,
    val required: Boolean,
    val schema: JsonObject,
)

/** A documented status. [schema] is null when the answer has no body. */
class ContractResponse(
    val status: String,
    val schema: JsonObject?,
)

/** A request body: its schema, and whether every request must send one. */
class ContractBody(
    val schema: JsonObject,
    val required: Boolean,
)

/** What a request may carry: its declared parameters, and its body. */
class ContractRequest(
    val parameters: List<ContractParameter>,
    val body: ContractBody?,
    /**
     * The largest body this operation accepts, in bytes: its requestBody's `x-max-body-bytes`, else the document's,
     * null when neither names one.
     */
    val maxBodyBytes: Long?,
)

class ContractOperation(
    val id: String,
    val method: String,
    val path: String,
    val request: ContractRequest,
    /** By status, including `default`. */
    val responses: Map<String, ContractResponse>,
) {
    val segments: List<String> = path.split('/')
    val parameters: List<ContractParameter> get() = request.parameters
    val requestBody: ContractBody? get() = request.body

    /** The documented answer for [status]: its own entry, or `default` for an error status. */
    fun response(status: Int): ContractResponse? =
        responses[status.toString()] ?: responses[DEFAULT_RESPONSE]?.takeIf { status >= FIRST_ERROR_STATUS }

    /** Success statuses, in document order. */
    val successStatuses: List<Int>
        get() = responses.keys.mapNotNull { it.toIntOrNull() }.filter { it in SUCCESS_STATUSES }
}

/** What a request matched, and the rules it broke. */
class RequestCheck(
    val operation: ContractOperation?,
    val violations: List<ContractViolation>,
)

/** The three answers each success is synthesized as. */
enum class ContractExample {
    /** Only required properties. */
    MINIMAL,

    /** Every property. */
    FULL,

    /** Every property, with nullable ones null, open-list values unknown, and an unknown property on each object. */
    NULLS_AND_UNKNOWN,
}

class Contract private constructor(
    val document: JsonObject,
) {
    val version: String = document.objectAt("info").stringAt("version")
    val paths: Set<String> = document.objectAt("paths").keys
    val schemas: Map<String, JsonObject> =
        document.objectAt("components").objectAt("schemas").mapValues { (_, schema) -> schema.jsonObject }
    val operations: List<ContractOperation>

    init {
        ContractShape(document).check()
        operations = readOperations()
    }

    fun operation(id: String): ContractOperation =
        operations.singleOrNull { it.id == id } ?: throw NoSuchElementException("No operation $id")

    /** The property names a component schema declares. */
    fun propertyNames(schemaName: String): Set<String> =
        schemas
            .getValue(schemaName)["properties"]
            ?.jsonObject
            ?.keys
            .orEmpty()

    /** The schema a local `$ref` names. */
    fun referenced(ref: String): JsonObject {
        val name = ref.removePrefix(SCHEMA_REF_PREFIX)
        require(ref.startsWith(SCHEMA_REF_PREFIX) && name in schemas) { "Unknown schema reference $ref" }
        return schemas.getValue(name)
    }

    /** The operation for [method] and a request [path] such as `/v1/me/passkeys/p1`. Literal segments win. */
    fun match(
        method: String,
        path: String,
    ): ContractOperation? {
        val segments = path.split('/')
        val candidates =
            operations.filter { operation ->
                operation.method == method.lowercase() &&
                    operation.segments.size == segments.size &&
                    operation.segments.zip(segments).all { (template, actual) ->
                        if (template.isTemplate()) actual.isNotEmpty() else template == actual
                    }
            }
        val best = candidates.maxOfOrNull { candidate -> candidate.segments.count { !it.isTemplate() } }
        val winners = candidates.filter { candidate -> candidate.segments.count { !it.isTemplate() } == best }
        check(winners.size <= 1) { "$method $path matches ${winners.map { it.id }}" }
        return winners.singleOrNull()
    }

    fun validate(
        value: JsonElement,
        schema: JsonObject,
        mode: ContractMode,
    ): List<ContractViolation> = SchemaCheck(this, mode).run(value, schema)

    /**
     * Checks a request a client sends: its operation, path and query parameters, and body. [bodyBytes] is the body's
     * length in bytes as sent, when known.
     */
    fun checkRequest(
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        body: JsonElement?,
        bodyBytes: Long? = null,
    ): RequestCheck {
        val operation = match(method, path)
        if (operation == null) {
            val violation = ContractViolation("", "operation", "no operation for $method $path")
            return RequestCheck(null, listOf(violation))
        }
        val violations = mutableListOf<ContractViolation>()
        val check = SchemaCheck(this, ContractMode.CONSUMER)
        for ((template, actual) in operation.segments.zip(path.split('/'))) {
            if (!template.isTemplate()) continue
            val name = template.removeSurrounding("{", "}")
            val parameter = operation.parameters.single { it.location == PATH && it.name == name }
            violations += check.run(parameterValue(actual, parameter.schema), parameter.schema, "{$name}")
        }
        val declared = operation.parameters.filter { it.location == QUERY }.associateBy { it.name }
        query.groupBy({ it.first }, { it.second }).forEach { (name, values) ->
            val parameter = declared[name]
            when {
                parameter == null -> violations += ContractViolation("?$name", "parameter", "not declared")
                values.size > 1 -> violations += ContractViolation("?$name", "parameter", "sent ${values.size} times")
                else ->
                    violations +=
                        check.run(parameterValue(values.single(), parameter.schema), parameter.schema, "?$name")
            }
        }
        declared.values.filter { it.required && query.none { (name, _) -> name == it.name } }.forEach {
            violations += ContractViolation("?${it.name}", "required", "missing")
        }
        val declaredBody = operation.requestBody
        when {
            declaredBody == null && body != null -> violations += ContractViolation("", "requestBody", "not declared")
            declaredBody != null && body != null -> violations += check.run(body, declaredBody.schema)
            declaredBody?.required == true -> violations += ContractViolation("", "requestBody", "missing")
        }
        violations += bodyLengthViolations(operation, bodyBytes)
        return RequestCheck(operation, violations)
    }

    private fun bodyLengthViolations(
        operation: ContractOperation,
        bodyBytes: Long?,
    ): List<ContractViolation> {
        val limit = operation.request.maxBodyBytes
        return if (bodyBytes != null && limit != null && bodyBytes > limit) {
            listOf(ContractViolation("", MAX_BODY_BYTES_KEY, "$bodyBytes bytes > $limit"))
        } else {
            emptyList()
        }
    }

    /** Checks an answer the API sends: a documented status, and a body that fits its schema. */
    fun checkResponse(
        operation: ContractOperation,
        status: Int,
        body: JsonElement?,
    ): List<ContractViolation> {
        val response =
            operation.response(status)
                ?: return listOf(ContractViolation("", "status", "$status is not documented for ${operation.id}"))
        val schema = response.schema ?: return emptyList()
        body ?: return listOf(ContractViolation("", "content", "$status needs a body"))
        return validate(body, schema, ContractMode.PROVIDER)
    }

    /** Answers that fit [schema], one per top-level `oneOf` branch. */
    fun examples(
        schema: JsonObject,
        example: ContractExample,
    ): List<JsonElement> {
        val branches = schema["oneOf"]?.jsonArray?.map { it.jsonObject } ?: listOf(schema)
        return branches.map { branch -> ExampleMaker(this, example).make(branch, emptyList(), "") }
    }

    private fun readOperations(): List<ContractOperation> {
        val documentLimit = document[MAX_BODY_BYTES_KEY]?.jsonPrimitive?.content?.toLong()
        return document.objectAt("paths").flatMap { (path, item) ->
            item.jsonObject.map { (method, value) ->
                val operation = value.jsonObject
                val body = operation["requestBody"]?.jsonObject
                ContractOperation(
                    id = operation.stringAt("operationId"),
                    method = method,
                    path = path,
                    request =
                        ContractRequest(
                            parameters = operation["parameters"]?.jsonArray.orEmpty().map { parameter(it.jsonObject) },
                            body =
                                body?.let {
                                    ContractBody(
                                        schema = checkNotNull(mediaSchema(it)),
                                        required = it["required"]?.jsonPrimitive?.booleanOrNull == true,
                                    )
                                },
                            maxBodyBytes =
                                body
                                    ?.get(MAX_BODY_BYTES_KEY)
                                    ?.jsonPrimitive
                                    ?.content
                                    ?.toLong() ?: documentLimit,
                        ),
                    responses =
                        operation.objectAt("responses").mapValues { (status, response) ->
                            ContractResponse(status, mediaSchema(response(response.jsonObject)))
                        },
                )
            }
        }
    }

    private fun parameter(element: JsonObject): ContractParameter {
        val parameter = element.resolveComponent("parameters")
        return ContractParameter(
            name = parameter.stringAt("name"),
            location = parameter.stringAt("in"),
            required = parameter["required"]?.jsonPrimitive?.booleanOrNull == true,
            schema = parameter.objectAt("schema"),
        )
    }

    private fun response(element: JsonObject) = element.resolveComponent("responses")

    private fun JsonObject.resolveComponent(kind: String): JsonObject {
        val ref = this[REF]?.jsonPrimitive?.content ?: return this
        return document.objectAt("components").objectAt(kind).objectAt(ref.removePrefix("#/components/$kind/"))
    }

    private fun mediaSchema(element: JsonObject): JsonObject? =
        element["content"]
            ?.jsonObject
            ?.get(JSON_MEDIA_TYPE)
            ?.jsonObject
            ?.objectAt("schema")

    companion object {
        fun load(file: File): Contract = parse(file.readText())

        fun parse(text: String): Contract = Contract(Json.parseToJsonElement(text).jsonObject)

        /** The hex SHA-256 of [file]'s bytes. */
        fun sha256(file: File): String =
            MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
    }
}

/** A path or query value as JSON of its schema's type, so `"12"` is checked as the integer 12. */
private fun parameterValue(
    raw: String,
    schema: JsonObject,
): JsonElement =
    when (schema["type"]?.jsonPrimitive?.content) {
        INTEGER, NUMBER -> raw.toBigDecimalOrNull()?.takeIf { raw.isCanonicalNumber() }?.let(::JsonPrimitive)
        BOOLEAN -> raw.toBooleanStrictOrNull()?.let(::JsonPrimitive)
        else -> null
    } ?: JsonPrimitive(raw)

/** Digits only, without leading zeros or a sign, as the API reads its numeric parameters. */
private fun String.isCanonicalNumber(): Boolean = matches(Regex("0|[1-9][0-9]*"))

private fun String.isTemplate() = startsWith("{") && endsWith("}")

/** Validates a value against a schema, collecting every violation. */
private class SchemaCheck(
    private val contract: Contract,
    private val mode: ContractMode,
) {
    private val violations = mutableListOf<ContractViolation>()

    fun run(
        value: JsonElement,
        schema: JsonObject,
        pointer: String = "",
    ): List<ContractViolation> {
        violations.clear()
        check(value, schema, pointer)
        return violations.toList()
    }

    private fun check(
        value: JsonElement,
        schema: JsonObject,
        pointer: String,
    ) {
        schema.keys.firstOrNull { it !in SCHEMA_KEYWORDS }?.let { throw UnsupportedContractFeature(pointer, it) }
        schema[REF]?.let { check(value, contract.referenced(it.jsonPrimitive.content), pointer) }
        schema["type"]?.let { type ->
            val types = type.typeNames()
            if (types.none { value.hasType(it) }) {
                return fail(pointer, "type", "expected ${types.joinToString(" or ")}, got ${value.typeName()}")
            }
        }
        schema["oneOf"]?.let { checkOneOf(value, it.jsonArray, pointer) }
        if (value is JsonNull) return
        schema["enum"]?.let { values ->
            if (value !in values.jsonArray) fail(pointer, "enum", "$value is not one of ${values.jsonArray}")
        }
        schema[EXTENSIBLE_ENUM]?.let { values ->
            if (value !in values.jsonArray) fail(pointer, EXTENSIBLE_ENUM, "$value is not one of ${values.jsonArray}")
        }
        when (value) {
            is JsonObject -> checkObject(value, schema, pointer)
            is JsonArray -> checkArray(value, schema, pointer)
            is JsonPrimitive ->
                if (value.isString) checkString(value.content, schema, pointer) else checkNumber(value, schema, pointer)
        }
    }

    private fun checkOneOf(
        value: JsonElement,
        branches: JsonArray,
        pointer: String,
    ) {
        val results = branches.map { branch -> SchemaCheck(contract, mode).run(value, branch.jsonObject, pointer) }
        if (results.none { it.isEmpty() }) {
            fail(pointer, "oneOf", "fits no branch: ${results.map { it.first() }}")
        }
    }

    private fun checkObject(
        value: JsonObject,
        schema: JsonObject,
        pointer: String,
    ) {
        schema["required"]?.jsonArray?.map { it.jsonPrimitive.content }?.filter { it !in value }?.forEach {
            fail(pointer.child(it), "required", "missing")
        }
        schema["dependentRequired"]?.jsonObject?.forEach { (present, needed) ->
            if (present in value) {
                needed.jsonArray.map { it.jsonPrimitive.content }.filter { it !in value }.forEach {
                    fail(pointer.child(it), "dependentRequired", "needed with $present")
                }
            }
        }
        val properties = schema["properties"]?.jsonObject ?: return
        value.forEach { (name, property) ->
            val propertySchema = properties[name]?.jsonObject
            when {
                propertySchema != null -> check(property, propertySchema, pointer.child(name))
                mode == ContractMode.CONSUMER -> fail(pointer.child(name), "properties", "not declared")
            }
        }
    }

    private fun checkArray(
        value: JsonArray,
        schema: JsonObject,
        pointer: String,
    ) {
        schema["maxItems"]?.let { max ->
            if (value.size > max.jsonPrimitive.content.toInt()) fail(pointer, "maxItems", "${value.size} > $max")
        }
        schema["items"]?.jsonObject?.let { items ->
            value.forEachIndexed { index, item -> check(item, items, pointer.child(index.toString())) }
        }
    }

    private fun checkString(
        value: String,
        schema: JsonObject,
        pointer: String,
    ) {
        val length = value.codePointCount(0, value.length).toBigDecimal()
        bound(schema, "minLength")?.let { min -> if (length < min) fail(pointer, "minLength", "$length < $min") }
        bound(schema, "maxLength")?.let { max -> if (length > max) fail(pointer, "maxLength", "$length > $max") }
        schema["pattern"]?.let { pattern ->
            if (!Regex(pattern.jsonPrimitive.content).containsMatchIn(value)) {
                fail(pointer, "pattern", "'$value' does not match ${pattern.jsonPrimitive.content}")
            }
        }
    }

    private fun checkNumber(
        value: JsonPrimitive,
        schema: JsonObject,
        pointer: String,
    ) {
        val number = value.content.toBigDecimalOrNull() ?: return
        bound(schema, "minimum")?.let { min -> if (number < min) fail(pointer, "minimum", "$number < $min") }
        bound(schema, "maximum")?.let { max -> if (number > max) fail(pointer, "maximum", "$number > $max") }
    }

    private fun bound(
        schema: JsonObject,
        keyword: String,
    ): BigDecimal? = schema[keyword]?.jsonPrimitive?.content?.let(::BigDecimal)

    private fun fail(
        pointer: String,
        rule: String,
        detail: String,
    ) {
        violations += ContractViolation(pointer, rule, detail)
    }
}

/** Synthesizes answers that fit a schema, for clients to decode. */
private class ExampleMaker(
    private val contract: Contract,
    private val example: ContractExample,
) {
    fun make(
        schema: JsonObject,
        refs: List<String>,
        pointer: String,
    ): JsonElement {
        schema[REF]?.let { ref ->
            val constraints = schema.keys - ANNOTATIONS - REF
            if (constraints.isNotEmpty()) throw UnsupportedContractFeature(pointer, "$constraints beside \$ref")
            val name = ref.jsonPrimitive.content
            if (refs.count { it == name } >= MAX_REF_DEPTH) throw RecursionLimit()
            return make(contract.referenced(name), refs + name, pointer)
        }
        schema["oneOf"]?.let { return make(it.jsonArray.first().jsonObject, refs, pointer) }
        val types = schema["type"]?.typeNames() ?: throw UnsupportedContractFeature(pointer, "a schema without a type")
        if (example == ContractExample.NULLS_AND_UNKNOWN && NULL in types) return JsonNull
        val type = types.singleOrNull { it != NULL } ?: throw UnsupportedContractFeature(pointer, "types $types")
        return when (type) {
            OBJECT -> makeObject(schema, refs, pointer)
            ARRAY -> makeArray(schema, refs, pointer)
            STRING -> makeString(schema, pointer)
            INTEGER, NUMBER -> makeNumber(schema)
            BOOLEAN -> JsonPrimitive(true)
            else -> throw UnsupportedContractFeature(pointer, "type $type")
        }
    }

    private fun makeObject(
        schema: JsonObject,
        refs: List<String>,
        pointer: String,
    ): JsonObject {
        val properties = schema["properties"]?.jsonObject.orEmpty()
        val required = schema["required"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
        val dependents = schema["dependentRequired"]?.jsonObject.orEmpty()
        val names =
            if (example == ContractExample.MINIMAL) {
                required +
                    required.flatMap { name -> dependents[name]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty() }
            } else {
                properties.keys.toList()
            }
        val values = linkedMapOf<String, JsonElement>()
        for (name in names.distinct()) {
            val property = properties[name]?.jsonObject ?: throw UnsupportedContractFeature(pointer, "undeclared $name")
            try {
                values[name] = make(property, refs, pointer.child(name))
            } catch (limit: RecursionLimit) {
                if (name in required) throw limit
            }
        }
        if (example == ContractExample.NULLS_AND_UNKNOWN) values[UNKNOWN_PROPERTY] = JsonPrimitive(true)
        return JsonObject(values)
    }

    private fun makeArray(
        schema: JsonObject,
        refs: List<String>,
        pointer: String,
    ): JsonArray {
        val items = schema["items"]?.jsonObject ?: throw UnsupportedContractFeature(pointer, "an array without items")
        if (schema["maxItems"]?.jsonPrimitive?.content == "0") return JsonArray(emptyList())
        return try {
            JsonArray(listOf(make(items, refs, pointer.child("0"))))
        } catch (_: RecursionLimit) {
            JsonArray(emptyList())
        }
    }

    private fun makeString(
        schema: JsonObject,
        pointer: String,
    ): JsonPrimitive {
        schema["enum"]?.let { return it.jsonArray.first().jsonPrimitive }
        schema[EXTENSIBLE_ENUM]?.let { values ->
            val known =
                values.jsonArray
                    .first()
                    .jsonPrimitive.content
            return JsonPrimitive(if (example == ContractExample.NULLS_AND_UNKNOWN) UNKNOWN_VALUE else known)
        }
        schema["pattern"]?.let { pattern ->
            // A pattern cannot be inverted in general, so only the ones the contract's answers use are known.
            val example =
                PATTERN_EXAMPLES[pattern.jsonPrimitive.content]
                    ?: throw UnsupportedContractFeature(pointer, "a pattern in an answer")
            return JsonPrimitive(example)
        }
        val min = schema["minLength"]?.jsonPrimitive?.content?.toInt() ?: 0
        val max = schema["maxLength"]?.jsonPrimitive?.content?.toInt() ?: Int.MAX_VALUE
        return JsonPrimitive(SAMPLE_TEXT.padEnd(min, 'x').take(max))
    }

    private fun makeNumber(schema: JsonObject): JsonPrimitive {
        schema["enum"]?.let { return it.jsonArray.first().jsonPrimitive }
        val minimum = schema["minimum"]?.jsonPrimitive?.content?.let(::BigDecimal)
        val maximum = schema["maximum"]?.jsonPrimitive?.content?.let(::BigDecimal)
        val value = minimum ?: BigDecimal.ONE.min(maximum ?: BigDecimal.ONE)
        return JsonPrimitive(value)
    }

    private class RecursionLimit : RuntimeException()
}

/** Refuses, when the document loads, every part of OpenAPI the checks above do not implement. */
private class ContractShape(
    private val document: JsonObject,
) {
    private val schemaNames = document.objectAt("components").objectAt("schemas").keys

    fun check() {
        document.allowOnly("", setOf("openapi", "info", "servers", "paths", "components", MAX_BODY_BYTES_KEY))
        document[MAX_BODY_BYTES_KEY]?.let { bodyLimit(it, "".child(MAX_BODY_BYTES_KEY)) }
        val version = document.stringAt("openapi")
        if (version != "3.1.0") throw UnsupportedContractFeature("/openapi", "version $version")
        document.objectAt("info").allowOnly(
            "/info",
            setOf("title", "version", "description", "license", MIN_BACKEND_VERSION),
        )
        for ((index, server) in document["servers"]?.jsonArray.orEmpty().withIndex()) {
            server.jsonObject.allowOnly("/servers/$index", setOf("url"))
        }
        val components = document.objectAt("components")
        components.allowOnly("/components", setOf("securitySchemes", "parameters", "responses", "schemas"))
        components.objectAt("schemas").forEach { (name, schema) -> schema(schema, "/components/schemas".child(name)) }
        components["parameters"]?.jsonObject?.forEach { (name, parameter) ->
            parameter(parameter.jsonObject, "/components/parameters".child(name))
        }
        components["responses"]?.jsonObject?.forEach { (name, response) ->
            response(response.jsonObject, "/components/responses".child(name))
        }
        val ids = mutableSetOf<String>()
        document.objectAt("paths").forEach { (path, item) ->
            item.jsonObject.forEach { (method, operation) ->
                val pointer = "/paths".child(path).child(method)
                if (method !in METHODS) throw UnsupportedContractFeature(pointer, "path item key $method")
                val id = operation(operation.jsonObject, path, pointer)
                if (!ids.add(id)) throw UnsupportedContractFeature(pointer, "a repeated operationId $id")
            }
        }
    }

    private fun operation(
        operation: JsonObject,
        path: String,
        pointer: String,
    ): String {
        operation.allowOnly(
            pointer,
            setOf(
                "summary",
                "description",
                "operationId",
                "security",
                "parameters",
                "requestBody",
                "responses",
                "deprecated",
            ),
        )
        val id =
            operation["operationId"]?.jsonPrimitive?.content
                ?: throw UnsupportedContractFeature(pointer, "no operationId")
        val parameters =
            operation["parameters"]?.jsonArray.orEmpty().mapIndexed { index, element ->
                val parameter = element.jsonObject
                val target =
                    parameter[REF]?.let { component("parameters", it.jsonPrimitive.content, pointer) } ?: parameter
                if (parameter[REF] == null) parameter(parameter, pointer.child("parameters").child("$index"))
                target
            }
        val templated =
            path
                .split('/')
                .filter { it.isTemplate() }
                .map { it.removeSurrounding("{", "}") }
                .toSet()
        val inPath = parameters.filter { it.stringAt("in") == PATH }.map { it.stringAt("name") }.toSet()
        if (templated != inPath) throw UnsupportedContractFeature(pointer, "path parameters $inPath for $templated")
        operation["requestBody"]?.jsonObject?.let { body ->
            body.allowOnly(
                pointer.child("requestBody"),
                setOf("required", "content", "description", MAX_BODY_BYTES_KEY),
            )
            body[MAX_BODY_BYTES_KEY]?.let { bodyLimit(it, pointer.child("requestBody").child(MAX_BODY_BYTES_KEY)) }
            content(body.objectAt("content"), pointer.child("requestBody").child("content"))
        }
        val responses = operation.objectAt("responses")
        if (DEFAULT_RESPONSE !in responses) throw UnsupportedContractFeature(pointer, "no default response")
        responses.forEach { (status, response) ->
            val responsePointer = pointer.child("responses").child(status)
            if (status != DEFAULT_RESPONSE && status.toIntOrNull() !in HTTP_STATUSES) {
                throw UnsupportedContractFeature(responsePointer, "status $status")
            }
            val ref = response.jsonObject[REF]?.jsonPrimitive?.content
            if (ref ==
                null
            ) {
                response(response.jsonObject, responsePointer)
            } else {
                component("responses", ref, responsePointer)
            }
        }
        operation["security"]?.jsonArray?.forEach { requirement ->
            requirement.jsonObject.keys.forEach { scheme ->
                document.objectAt("components")["securitySchemes"]?.jsonObject?.get(scheme)
                    ?: throw UnsupportedContractFeature(pointer.child("security"), "unknown scheme $scheme")
            }
        }
        return id
    }

    /** A body limit is a positive whole number of bytes: `"10"`, `0`, `-1` and `1.5` fail when the document loads. */
    private fun bodyLimit(
        value: JsonElement,
        pointer: String,
    ) {
        val bytes = (value as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toLongOrNull()
        if (bytes == null || bytes <= 0) throw UnsupportedContractFeature(pointer, "a body limit $value")
    }

    private fun parameter(
        parameter: JsonObject,
        pointer: String,
    ) {
        parameter.allowOnly(pointer, setOf("name", "in", "required", "description", "schema", "deprecated"))
        val location = parameter.stringAt("in")
        if (location != PATH && location != QUERY) throw UnsupportedContractFeature(pointer, "a parameter in $location")
        if (location == PATH && parameter["required"]?.jsonPrimitive?.booleanOrNull != true) {
            throw UnsupportedContractFeature(pointer, "an optional path parameter")
        }
        val schema = parameter.objectAt("schema")
        schema(schema, pointer.child("schema"))
        val type = schema["type"]?.typeNames()?.singleOrNull()
        if (type !in
            setOf(STRING, INTEGER, NUMBER, BOOLEAN)
        ) {
            throw UnsupportedContractFeature(pointer, "a parameter of type $type")
        }
    }

    private fun response(
        response: JsonObject,
        pointer: String,
    ) {
        response.allowOnly(pointer, setOf("description", "content"))
        response["content"]?.let { content(it.jsonObject, pointer.child("content")) }
    }

    private fun content(
        content: JsonObject,
        pointer: String,
    ) {
        content.allowOnly(pointer, setOf(JSON_MEDIA_TYPE))
        content.objectAt(JSON_MEDIA_TYPE).let { media ->
            media.allowOnly(pointer.child(JSON_MEDIA_TYPE), setOf("schema"))
            schema(media.objectAt("schema"), pointer.child(JSON_MEDIA_TYPE).child("schema"))
        }
    }

    /** The component a local `$ref` of [kind], such as `parameters`, names. */
    private fun component(
        kind: String,
        ref: String,
        pointer: String,
    ): JsonObject {
        val prefix = "#/components/$kind/"
        val found = document.objectAt("components")[kind]?.jsonObject?.get(ref.removePrefix(prefix))
        if (!ref.startsWith(prefix) || found !is JsonObject) throw UnsupportedContractFeature(pointer, "reference $ref")
        return found
    }

    @Suppress("CyclomaticComplexMethod")
    private fun schema(
        element: JsonElement,
        pointer: String,
    ) {
        val schema =
            element as? JsonObject ?: throw UnsupportedContractFeature(pointer, "a schema that is not an object")
        val unknown = schema.keys.firstOrNull { it !in SCHEMA_KEYWORDS }
        if (unknown != null) throw UnsupportedContractFeature(pointer.child(unknown), "keyword $unknown")
        schema[REF]?.jsonPrimitive?.content?.let { ref ->
            if (!ref.startsWith(SCHEMA_REF_PREFIX) || ref.removePrefix(SCHEMA_REF_PREFIX) !in schemaNames) {
                throw UnsupportedContractFeature(pointer.child(REF), "reference $ref")
            }
        }
        schema["type"]?.let { type ->
            val names = type.typeNames()
            val known = names.isNotEmpty() && names.all { it in TYPES }
            if (!known) throw UnsupportedContractFeature(pointer.child("type"), "type $type")
        }
        val properties = schema["properties"]?.jsonObject
        properties?.forEach { (name, property) -> schema(property, pointer.child("properties").child(name)) }
        schema["required"]?.jsonArray?.forEach { name ->
            if (properties?.containsKey(name.jsonPrimitive.content) != true) {
                throw UnsupportedContractFeature(
                    pointer.child("required"),
                    "required ${name.jsonPrimitive.content} is not a property",
                )
            }
        }
        schema["items"]?.let { schema(it, pointer.child("items")) }
        for ((index, branch) in schema["oneOf"]?.jsonArray.orEmpty().withIndex()) {
            schema(branch, pointer.child("oneOf").child("$index"))
        }
        listOf("enum", EXTENSIBLE_ENUM).forEach { keyword ->
            schema[keyword]?.let { values ->
                val plainValues = values is JsonArray && values.all { it is JsonPrimitive && it !is JsonNull }
                if (!plainValues || values.jsonArray.isEmpty()) {
                    throw UnsupportedContractFeature(pointer.child(keyword), "values $values")
                }
            }
        }
        listOf("minimum", "maximum", "minLength", "maxLength", "maxItems").forEach { keyword ->
            schema[keyword]?.let { bound ->
                if (bound !is JsonPrimitive || bound.isString || bound.content.toBigDecimalOrNull() == null) {
                    throw UnsupportedContractFeature(pointer.child(keyword), "bound $bound")
                }
            }
        }
        schema["pattern"]?.let { Regex(it.jsonPrimitive.content) }
        schema["dependentRequired"]?.jsonObject?.forEach { (name, needed) ->
            val declared = listOf(name) + needed.jsonArray.map { it.jsonPrimitive.content }
            if (declared.any { properties?.containsKey(it) != true }) {
                throw UnsupportedContractFeature(pointer.child("dependentRequired"), "names outside the properties")
            }
        }
    }
}

private fun JsonObject.allowOnly(
    pointer: String,
    keys: Set<String>,
) {
    this.keys.firstOrNull { it !in keys }?.let { throw UnsupportedContractFeature(pointer.child(it), "key $it") }
}

private fun JsonObject.objectAt(key: String): JsonObject =
    this[key]?.jsonObject ?: throw NoSuchElementException("No object $key")

private fun JsonObject.stringAt(key: String): String =
    this[key]?.jsonPrimitive?.content ?: throw NoSuchElementException("No string $key")

private fun JsonElement.typeNames(): List<String> =
    when (this) {
        is JsonArray -> map { it.jsonPrimitive.content }
        else -> listOf(jsonPrimitive.content)
    }

private fun JsonElement.hasType(type: String): Boolean {
    val primitive = this as? JsonPrimitive
    val number = primitive?.takeIf { it !is JsonNull && !it.isString }?.content?.toBigDecimalOrNull()
    return when (type) {
        NULL -> this is JsonNull
        OBJECT -> this is JsonObject
        ARRAY -> this is JsonArray
        STRING -> primitive != null && primitive.isString
        BOOLEAN -> primitive != null && primitive !is JsonNull && !primitive.isString && primitive.booleanOrNull != null
        INTEGER -> number != null && (number.signum() == 0 || number.stripTrailingZeros().scale() <= 0)
        NUMBER -> number != null
        else -> false
    }
}

private fun JsonElement.typeName(): String =
    when {
        this is JsonNull -> NULL
        this is JsonObject -> OBJECT
        this is JsonArray -> ARRAY
        hasType(STRING) -> STRING
        hasType(BOOLEAN) -> BOOLEAN
        else -> NUMBER
    }

/** A JSON pointer one level down, escaped as RFC 6901 asks. */
private fun String.child(key: String) = "$this/${key.replace("~", "~0").replace("/", "~1")}"

const val SCHEMA_REF_PREFIX = "#/components/schemas/"
const val EXTENSIBLE_ENUM = "x-extensible-enum"

/** The oldest API version the clients built from this contract work with; the web deployment checks it first. */
const val MIN_BACKEND_VERSION = "x-min-backend-version"

/**
 * The largest request body in bytes: at the document's root for every operation, and on a requestBody that names its
 * own.
 */
const val MAX_BODY_BYTES_KEY = "x-max-body-bytes"
private const val REF = "\$ref"
private const val DEFAULT_RESPONSE = "default"
private const val FIRST_ERROR_STATUS = 400
private val SUCCESS_STATUSES = 200..299
private val HTTP_STATUSES = 100..599
private const val JSON_MEDIA_TYPE = "application/json"
private const val PATH = "path"
private const val QUERY = "query"
private const val NULL = "null"
private const val OBJECT = "object"
private const val ARRAY = "array"
private const val STRING = "string"
private const val INTEGER = "integer"
private const val NUMBER = "number"
private const val BOOLEAN = "boolean"
private val TYPES = setOf(NULL, OBJECT, ARRAY, STRING, INTEGER, NUMBER, BOOLEAN)
private val METHODS = setOf("get", "put", "post", "delete", "patch")
private val ANNOTATIONS = setOf("description", "summary", "format", "deprecated")

/** Every schema keyword the checks implement. Anything else fails when the contract loads. */
val SCHEMA_KEYWORDS =
    setOf(
        "type",
        "properties",
        "required",
        "items",
        "enum",
        EXTENSIBLE_ENUM,
        "oneOf",
        REF,
        "minimum",
        "maximum",
        "minLength",
        "maxLength",
        "maxItems",
        "pattern",
        "dependentRequired",
    ) + ANNOTATIONS

/** How often a schema may contain itself in a synthesized answer, so GameItem.canonical is exercised once. */
private const val MAX_REF_DEPTH = 2
private const val SAMPLE_TEXT = "text"

// A value for each pattern the contract's answers carry: a month, a day, and the first 8 characters of a list's ID,
// as the public profile writes them.
private val PATTERN_EXAMPLES =
    mapOf(
        "^[0-9]{4}-[0-9]{2}$" to "2026-03",
        "^[0-9]{4}-[0-9]{2}-[0-9]{2}$" to "2026-03-12",
        "^[0-9a-f]{8}$" to "3f2a1c4e",
    )

/** An open-list value no contract lists, as a newer API could send. */
const val UNKNOWN_VALUE = "value_from_a_newer_api"

/** A property no contract lists, as a newer API could send. */
const val UNKNOWN_PROPERTY = "property_from_a_newer_api"
