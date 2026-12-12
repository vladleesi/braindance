// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The contract checks themselves: each keyword accepts a fitting value and refuses a broken one. */
class ContractValidatorTest {
    private class Case(
        val keyword: String,
        val schema: String,
        val valid: String,
        val invalid: String,
        val mode: ContractMode = ContractMode.PROVIDER,
    )

    private val cases =
        listOf(
            Case("type", """{"type": "integer"}""", "3", "\"3\""),
            Case("type", """{"type": ["string", "null"]}""", "null", "1"),
            Case("type", """{"type": "boolean"}""", "true", "\"true\""),
            Case("type", """{"type": "number"}""", "1.5", "null"),
            Case("type", """{"type": "array", "items": {"type": "string"}}""", "[]", "{}"),
            Case(
                "properties",
                """{"type": "object", "properties": {"a": {"type": "string"}}}""",
                """{"a": "x"}""",
                """{"a": 1}""",
            ),
            Case(
                "properties",
                """{"type": "object", "properties": {"a": {"type": "string"}}}""",
                """{"a": "x"}""",
                """{"a": "x", "b": 1}""",
                ContractMode.CONSUMER,
            ),
            Case(
                "required",
                """{"type": "object", "required": ["a"], "properties": {"a": {"type": "string"}}}""",
                """{"a": "x"}""",
                "{}",
            ),
            Case("items", """{"type": "array", "items": {"type": "integer"}}""", "[1, 2]", """[1, "2"]"""),
            Case("enum", """{"type": "string", "enum": ["a", "b"]}""", "\"b\"", "\"c\""),
            Case(EXTENSIBLE_ENUM, """{"type": "string", "x-extensible-enum": ["a"]}""", "\"a\"", "\"z\""),
            Case(
                "oneOf",
                """{"oneOf": [{"${'$'}ref": "#/components/schemas/Small"}, {"type": "integer"}]}""",
                "7",
                "{}",
            ),
            Case("\$ref", """{"${'$'}ref": "#/components/schemas/Small"}""", """{"n": 1}""", """{"n": "1"}"""),
            Case("minimum", """{"type": "integer", "minimum": 1}""", "1", "0"),
            Case("maximum", """{"type": "integer", "maximum": 50}""", "50", "51"),
            Case("minLength", """{"type": "string", "minLength": 2}""", "\"ab\"", "\"a\""),
            Case("maxLength", """{"type": "string", "maxLength": 2}""", "\"ab\"", "\"abc\""),
            Case("maxItems", """{"type": "array", "maxItems": 1, "items": {"type": "integer"}}""", "[1]", "[1, 2]"),
            Case("pattern", """{"type": "string", "pattern": "^[a-z]{2}$"}""", "\"ab\"", "\"aB\""),
            Case(
                "dependentRequired",
                """{"type": "object", "properties": {"a": {"type": "string"}, "b": {"type": "string"}},
                    "dependentRequired": {"a": ["b"]}}""",
                """{"a": "x", "b": "y"}""",
                """{"a": "x"}""",
            ),
            Case(
                "description",
                """{"type": "string", "description": "d", "format": "f", "deprecated": true}""",
                "\"x\"",
                "1",
            ),
        )

    @Test
    fun everyKeywordAcceptsAndRefuses() {
        for (case in cases) {
            val contract = contractWith(case.schema)
            val schema = contract.schemas.getValue("Subject")
            assertEquals(
                emptyList(),
                contract.validate(json(case.valid), schema, case.mode),
                "${case.keyword} ${case.valid}",
            )
            val violations = contract.validate(json(case.invalid), schema, case.mode)
            assertTrue(violations.isNotEmpty(), "${case.keyword} accepted ${case.invalid}")
        }
        val implemented = cases.map { it.keyword }.toSet() + setOf("format", "deprecated", "summary")
        assertEquals(SCHEMA_KEYWORDS, implemented, "every implemented keyword has a case")
    }

    @Test
    fun unsupportedKeywordsAreRefusedWhenTheContractLoads() {
        for (keyword in listOf(
            "allOf",
            "anyOf",
            "not",
            "additionalProperties",
            "const",
            "minItems",
            "if",
            "exclusiveMinimum",
        )) {
            val error =
                assertFailsWith<UnsupportedContractFeature>(keyword) {
                    contractWith("""{"type": "object", "properties": {"a": {"$keyword": []}}}""")
                }
            assertTrue("/components/schemas/Subject/properties/a/$keyword" in error.message.orEmpty(), error.message)
        }
    }

    @Test
    fun unsupportedDocumentPartsAreRefused() {
        val refused =
            mapOf(
                "a header parameter" to
                    operation(""""parameters": [{"name": "h", "in": "header", "schema": {"type": "string"}}],"""),
                "a response header" to operation("", response = """{"description": "x", "headers": {}}"""),
                "a form body" to
                    operation(""""requestBody": {"content": {"application/x-www-form-urlencoded": {"schema": {}}}},"""),
                "no default answer" to operation("", default = false),
                "an undeclared path parameter" to operation("", path = "/v1/things/{id}"),
                "a required name outside the properties" to
                    contractText("""{"type": "object", "required": ["b"], "properties": {"a": {"type": "string"}}}"""),
                "an unknown reference" to contractText("""{"${'$'}ref": "#/components/schemas/Missing"}"""),
                "an unknown type" to contractText("""{"type": "date"}"""),
                "an unknown info key" to
                    """{"openapi": "3.1.0", "info": {"title": "t", "version": "1", "x-other": "1"}, "paths": {},
                       "components": {"schemas": {}}}""",
            )
        refused.forEach { (what, text) -> assertFailsWith<UnsupportedContractFeature>(what) { Contract.parse(text) } }
        Contract.parse(operation(""))
    }

    @Test
    fun requestsAreMatchedAndChecked() {
        val contract = Contract.load(File(System.getProperty("apiContractFile")))
        // A literal segment wins over a template: register/options is no passkey ID.
        assertEquals("passkeyRegistrationOptions", contract.match("POST", "/v1/me/passkeys/register/options")?.id)
        assertEquals("renamePasskey", contract.match("PATCH", "/v1/me/passkeys/register")?.id)
        assertEquals(null, contract.match("PUT", "/v1/me/passkeys/p1"))
        val rules =
            mapOf(
                "?pageSize" to
                    contract.checkRequest(
                        "GET",
                        "/v1/games/search",
                        listOf(
                            "q" to "ab",
                            "page" to "1",
                            "pageSize" to "51",
                        ),
                        null,
                    ),
                "?q" to
                    contract.checkRequest("GET", "/v1/games/search", listOf("page" to "1", "pageSize" to "20"), null),
                "?extra" to contract.checkRequest("GET", "/v1/games/trending", listOf("extra" to "1"), null),
                "?page" to contract.checkRequest("GET", "/v1/games/trending", listOf("page" to "01"), null),
                "{provider}" to contract.checkRequest("POST", "/v1/auth/github/start", emptyList(), json("{}")),
                "/retry_attempt" to
                    contract.checkRequest(
                        "POST",
                        "/v1/auth/refresh",
                        emptyList(),
                        json("""{"retry_key": "${"k".repeat(32)}"}"""),
                    ),
            )
        rules.forEach { (pointer, check) ->
            assertTrue(check.violations.any { it.pointer == pointer }, "$pointer: ${check.violations}")
        }
        val ok =
            contract.checkRequest(
                "GET",
                "/v1/games/search",
                listOf("q" to "ab", "page" to "2", "pageSize" to "20"),
                null,
            )
        assertEquals(emptyList(), ok.violations)
    }

    @Test
    fun answersNeedADocumentedStatusAndBody() {
        val contract = Contract.load(File(System.getProperty("apiContractFile")))
        val giveaway = contract.operation("giveaway")
        assertTrue(contract.checkResponse(giveaway, 201, null).any { it.rule == "status" })
        assertTrue(contract.checkResponse(giveaway, 200, null).any { it.rule == "content" })
        assertEquals(emptyList(), contract.checkResponse(giveaway, 503, json("""{"error": {"code": "unavailable"}}""")))
        assertTrue(contract.checkResponse(giveaway, 404, json("""{"error": {"code": "new_code"}}""")).isNotEmpty())
    }

    @Test
    fun examplesFitTheirSchemasAndStopAtSelfReference() {
        val contract = Contract.load(File(System.getProperty("apiContractFile")))
        // As answers refer to it: a list of GameItem references.
        val gameItem = Json.parseToJsonElement("""{"${'$'}ref": "${SCHEMA_REF_PREFIX}GameItem"}""").jsonObject
        for (example in listOf(ContractExample.MINIMAL, ContractExample.FULL)) {
            val answer = contract.examples(gameItem, example).single()
            assertEquals(emptyList(), contract.validate(answer, gameItem, ContractMode.PROVIDER), "$example")
        }
        val full = contract.examples(gameItem, ContractExample.FULL).single().jsonObject
        val canonical = full.getValue("canonical").jsonObject
        assertTrue("canonical" !in canonical, "GameItem.canonical stops after one level")
    }

    private fun json(text: String) = Json.parseToJsonElement(text)

    private fun contractWith(schema: String): Contract = Contract.parse(contractText(schema))

    private fun contractText(schema: String): String =
        """
        {"openapi": "3.1.0", "info": {"title": "t", "version": "1"}, "paths": {},
         "components": {"schemas": {"Subject": $schema,
           "Small": {"type": "object", "required": ["n"], "properties": {"n": {"type": "integer"}}}}}}
        """.trimIndent()

    private fun operation(
        extra: String,
        response: String = """{"description": "x"}""",
        default: Boolean = true,
        path: String = "/v1/things",
    ): String {
        val defaultAnswer = if (default) """, "default": {"description": "error"}""" else ""
        return """
            {"openapi": "3.1.0", "info": {"title": "t", "version": "1"},
             "paths": {"$path": {"get": {"operationId": "things", $extra
               "responses": {"200": $response$defaultAnswer}}}},
             "components": {"schemas": {}}}
            """.trimIndent()
    }
}
