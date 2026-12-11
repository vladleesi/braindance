// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.api

import dev.vladleesi.braindanceapp.data.api.remote.GamerPowerRemote
import dev.vladleesi.braindanceapp.data.api.remote.GamesRemote
import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.PasskeyAssertion
import dev.vladleesi.braindanceapp.data.auth.RefreshOutcome
import dev.vladleesi.braindanceapp.data.auth.SignInResponse
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Every request the app can send fits docs/openapi.json, and the app reads every answer the contract allows: only the
 * required fields, every field, and every field with nullable ones null and open lists holding values from a newer API.
 */
class ApiClientConformanceTest {
    private val contract = Contract.load(File(System.getProperty("apiContractFile")))
    private val dispatcher = StandardTestDispatcher()

    /** The next answer: a status and a body, or no body. */
    private var answer: Pair<Int, String?> = HttpStatusCode.OK.value to null
    private val requests = mutableListOf<HttpRequestData>()
    private val client =
        mockBackendClient(dispatcher) { request ->
            requests += request
            val (status, body) = answer
            val headers =
                if (body ==
                    null
                ) {
                    headersOf()
                } else {
                    headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                }
            respond(body.orEmpty(), HttpStatusCode.fromValue(status), headers)
        }
    private val games = GamesRemote(client)
    private val giveaways = GamerPowerRemote(client)
    private val auth = AuthRemote(client)

    /** One call of the app's remotes per contract operation, keyed by its operationId. */
    private val calls: Map<String, suspend () -> Any?> =
        mapOf(
            "trendingNow" to { games.trendingNow(page = 2) },
            "mostAnticipated" to { games.mostAnticipated(pageSize = PAGE_SIZE, page = 2) },
            "popularAllTime" to { games.allTime(page = 2) },
            "topGamesOfYear" to { games.topOfYear() },
            "releasingThisWeek" to { games.releasingThisWeek() },
            "gameDetails" to { games.gameDetails(GAME_ID) },
            "recommendations" to { games.recommendations(GAME_ID) },
            "search" to { games.search("sample game", page = 2, pageSize = PAGE_SIZE) },
            "events" to { games.events() },
            "eventGames" to { games.eventGames(GAME_ID) },
            "giveaways" to { giveaways.giveaways() },
            "giveaway" to { giveaways.giveaway(GAME_ID) },
            "nonce" to { auth.nonce() },
            "nativeSignIn" to { auth.nativeSignIn(NativeProvider.Apple, "id-token", "nonce", "Sam", DEVICE) },
            "webStart" to { auth.webStart(NativeProvider.Google, "/account") },
            "refresh" to { auth.refresh("refresh-token", RETRY_KEY, retryAttempt = 2).rotated() },
            "logout" to { auth.logout("refresh-token") },
            "logoutEverywhere" to { auth.logoutEverywhere() },
            "emailSignUp" to { auth.emailSignUp(EMAIL, "a long password", "Sam") },
            "emailVerify" to { auth.emailVerify(EMAIL, CODE, DEVICE) },
            "passwordSignIn" to { auth.passwordSignIn(EMAIL, "a long password", DEVICE) },
            "passwordResetStart" to { auth.passwordResetStart(EMAIL) },
            "passwordReset" to { auth.passwordReset(EMAIL, CODE, "a new password") },
            "mfaVerify" to { auth.mfaVerify("mfa-token", passkey = PasskeyAssertion("request", CREDENTIAL)) },
            "mfaPasskeyOptions" to { auth.mfaPasskeyOptions("mfa-token") },
            "passkeySignInOptions" to { auth.passkeySignInOptions() },
            "passkeySignIn" to { auth.passkeySignIn(PasskeyAssertion("request", CREDENTIAL), DEVICE) },
            "account" to { auth.account() },
            "deleteAccount" to { auth.deleteAccount() },
            "sessions" to { auth.sessions() },
            "revokeSession" to { auth.revokeSession("session-1") },
            "link" to { auth.link(NativeProvider.Google, "id-token", "nonce") },
            "webLinkStart" to { auth.webLinkStart(NativeProvider.Google, "/account") },
            "unlink" to { auth.unlink("identity-1") },
            "stepUp" to { auth.stepUp(code = CODE) },
            "stepUpPasskeyOptions" to { auth.stepUpPasskeyOptions() },
            "totpSetup" to { auth.totpSetup() },
            "totpDisable" to { auth.totpDisable() },
            "totpConfirm" to { auth.totpConfirm(CODE) },
            "newRecoveryCodes" to { auth.newRecoveryCodes() },
            "passkeys" to { auth.passkeys() },
            "passkeyRegistrationOptions" to { auth.passkeyRegistrationOptions() },
            "registerPasskey" to { auth.registerPasskey("request", CREDENTIAL, "Laptop") },
            "renamePasskey" to { auth.renamePasskey("passkey-1", "Laptop") },
            "deletePasskey" to { auth.deletePasskey("passkey-1") },
            "addEmailStart" to { auth.addEmailStart(EMAIL) },
            "addEmailVerify" to { auth.addEmailVerify(EMAIL, CODE) },
            "setPassword" to { auth.setPassword("a new password") },
            "removePassword" to { auth.removePassword() },
        )

    @Test
    fun everyOperationHasAClientCall() {
        assertEquals(contract.operations.map { it.id }.toSortedSet(), calls.keys.toSortedSet())
    }

    @Test
    fun everyRequestFitsAndEveryAnswerIsRead() =
        runTest(dispatcher) {
            val failures = mutableListOf<String>()
            for (operation in contract.operations) {
                for (status in operation.successStatuses) {
                    for ((example, branch, body) in answers(operation, status)) {
                        val label = example?.let { "$it, branch $branch" } ?: "no body"
                        failures +=
                            exchange(operation, status, example, body).map { "${operation.id} $status $label: $it" }
                    }
                }
            }
            assertEquals(emptyList(), failures, failures.joinToString("\n"))
        }

    @Test
    fun aDocumentedErrorBecomesAnAuthException() =
        runTest(dispatcher) {
            val operation = contract.operation("passwordSignIn")
            val unauthorized = HttpStatusCode.Unauthorized.value
            val schema = checkNotNull(operation.response(unauthorized)?.schema)
            val envelope = contract.examples(schema, ContractExample.MINIMAL).single()
            assertEquals(emptyList(), contract.validate(envelope, schema, ContractMode.PROVIDER))
            answer = unauthorized to envelope.toString()
            val code =
                envelope.jsonObject
                    .getValue("error")
                    .jsonObject
                    .getValue("code")
                    .jsonPrimitive.content
            val error =
                try {
                    calls.getValue(operation.id)()
                    null
                } catch (expected: AuthException) {
                    expected
                }
            assertEquals(AuthProblem.fromCode(unauthorized, code), error?.problem)
        }

    /** The answers to send for [status]: no body when it has none, otherwise three per `oneOf` branch. */
    private fun answers(
        operation: ContractOperation,
        status: Int,
    ): List<Triple<ContractExample?, Int, String?>> {
        val schema = operation.response(status)?.schema ?: return listOf(Triple(null, 0, null))
        return ContractExample.entries.flatMap { example ->
            contract.examples(schema, example).mapIndexed { branch, body -> Triple(example, branch, body.toString()) }
        }
    }

    /** Sends the operation's call once against [body] and returns what went wrong. */
    private suspend fun exchange(
        operation: ContractOperation,
        status: Int,
        example: ContractExample?,
        body: String?,
    ): List<String> {
        val problems = mutableListOf<String>()
        val parsed = body?.let(Json::parseToJsonElement)
        if (parsed != null && example != ContractExample.NULLS_AND_UNKNOWN) {
            // The synthesized answers must fit, or this test would prove nothing. The last kind breaks the contract on
            // purpose, as a newer API would.
            problems += contract.checkResponse(operation, status, parsed).map { "synthesized answer: $it" }
        }
        requests.clear()
        answer = status to body
        val result =
            try {
                calls.getValue(operation.id)()
            } catch (error: CancellationException) {
                throw error
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                val cause = generateSequence(error.cause) { it.cause }.lastOrNull()
                problems += "the call failed: $error${cause?.let { ", caused by $it" }.orEmpty()}"
                null
            }
        if (result is SignInResponse && parsed != null) {
            val pending = parsed.jsonObject.containsKey("mfa_required")
            if (pending != (result is SignInResponse.SecondFactorNeeded)) problems += "read as $result"
        }
        if (requests.size != 1) problems += "sent ${requests.size} requests"
        requests.firstOrNull()?.let { problems += checkRequest(operation, it) }
        return problems
    }

    private fun checkRequest(
        operation: ContractOperation,
        request: HttpRequestData,
    ): List<String> {
        val query =
            request.url.parameters
                .entries()
                .flatMap { (name, values) -> values.map { name to it } }
        val content = request.body
        val body =
            when (content) {
                is TextContent -> Json.parseToJsonElement(content.text)
                is OutgoingContent.NoContent -> null
                else -> return listOf("a body of ${content::class.simpleName}")
            }
        val problems = mutableListOf<String>()
        if (body != null && content.contentType?.match(ContentType.Application.Json) != true) {
            problems += "a body of type ${content.contentType}"
        }
        val check = contract.checkRequest(request.method.value, request.url.encodedPath, query, body)
        if (check.operation?.id != operation.id) problems += "matched ${check.operation?.id}"
        problems += check.violations.map { "request $it" }
        return problems
    }

    private fun RefreshOutcome.rotated(): RefreshOutcome {
        check(this is RefreshOutcome.Rotated) { "not rotated: $this" }
        return this
    }

    private companion object {
        const val GAME_ID = 101
        const val PAGE_SIZE = 20
        const val DEVICE = "Pixel 9"
        const val EMAIL = "person@example.com"
        const val CODE = "123456"
        val RETRY_KEY = "k".repeat(32)
        val CREDENTIAL: JsonObject =
            JsonObject(
                mapOf(
                    "id" to JsonPrimitive("credential"),
                    "type" to JsonPrimitive("public-key"),
                ),
            )
    }
}
