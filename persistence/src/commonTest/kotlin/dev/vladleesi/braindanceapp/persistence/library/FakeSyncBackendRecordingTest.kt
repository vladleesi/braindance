// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * The fake of the library API answers every recorded request as the real server did. The recordings hold synthetic
 * data that the API's maintainers recorded from the server itself. A fake that disagrees with one is wrong, not the
 * recording: fix the fake, or record again when the server changed.
 */
class FakeSyncBackendRecordingTest {
    private val scenarios by lazy { loadRecordings() }

    @Test
    fun theFakeAnswersEveryRecordedRequestAsTheServerDid() =
        runTest {
            val failures = scenarios.mapNotNull { scenario -> replay(scenario)?.let { "${scenario.id}: $it" } }
            assertEquals(emptyList(), failures, "${scenarios.size} scenarios replayed")
        }

    @Test
    fun theRecordingsAreInTheNormalFormBothSidesWrite() {
        val failures =
            scenarios.flatMap { scenario ->
                scenario.steps.mapIndexedNotNull { index, step ->
                    val body = step.answer.body ?: return@mapIndexedNotNull null
                    val normalized = AnswerNormalizer(START).body(body)
                    firstDifference(body, normalized)?.let { "${scenario.id} step ${index + 1}: $it" }
                }
            }
        assertEquals(emptyList(), failures)
    }

    @Test
    fun theRecordingsCoverEverySyncGroupAndNinetySevenScenarios() {
        assertEquals(97, scenarios.size)
        assertEquals(scenarios.size, scenarios.map { it.id }.toSet().size)
        assertTrue(scenarios.all { scenario -> scenario.steps.isNotEmpty() })
    }

    @Test
    fun aBodyTooLongToStoreIsTheSameTextOnBothSides() {
        scenarios.flatMap { it.steps }.mapNotNull { it.request.bodySummary }.forEach {
            assertEquals(it.bytes, it.text().length)
        }
    }

    /** Plays [scenario] against a new fake. Returns what differed first, or null when every answer is as recorded. */
    private suspend fun replay(scenario: RecordedScenario): String? {
        var time = START
        val fake = FakeSyncBackend { time }
        fake.limits = scenario.limits
        fake.tombstoneCap = scenario.tombstones
        fake.unknownGames += scenario.unknownGames
        val client = HttpClient(MockEngine { fake.handle(this, it) })
        val normalizer = AnswerNormalizer(START)
        try {
            scenario.steps.forEachIndexed { index, step ->
                time = START + step.atMillis
                fake.igdbDown = !step.igdbUp
                fake.script = if (step.scripted) scriptFor(step) else { _, _ -> null }
                val answer = send(client, normalizer, step)
                difference(step, answer)?.let { return "step ${index + 1} at ${offsetText(step.atMillis)}: $it" }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            // A fake that cannot even read a request is as wrong as one that answers differently.
            return "the fake failed with ${error::class.simpleName}: ${error.message}"
        } finally {
            client.close()
        }
        return null
    }

    /** An answer the fake does not work out on its own: a limit, a size, a content type, or a missing token. */
    private fun scriptFor(step: RecordedStep): (String, Int) -> Scripted? {
        val code = errorCode(step.answer.body)
        val retryAfter = step.answer.headers["Retry-After"]?.toInt()
        return { _, _ -> Scripted.Status(step.answer.status, code, retryAfter) }
    }

    private fun errorCode(body: JsonElement?): String? =
        ((body as? JsonObject)?.get("error") as? JsonObject)?.get("code")?.let {
            (it as? JsonPrimitive)?.content
        }

    private class Answer(
        val status: Int,
        val headers: Map<String, String>,
        val body: JsonElement?,
    )

    private suspend fun send(
        client: HttpClient,
        normalizer: AnswerNormalizer,
        step: RecordedStep,
    ): Answer {
        val request = step.request
        val text =
            request.bodySummary?.text()
                ?: request.body?.let { Json.encodeToString(JsonElement.serializer(), normalizer.denormalize(it)) }
        val response =
            client.request("https://api.test${request.path}") {
                method = HttpMethod.parse(request.method)
                request.query.forEach { (name, value) -> parameter(name, normalizer.real(value)) }
                request.headers.forEach { (name, value) -> header(name, normalizer.real(value)) }
                if (text != null) {
                    contentType(ContentType.parse(request.contentType ?: "application/json"))
                    setBody(text)
                }
            }
        val headers =
            buildMap {
                response.headers[HttpHeaders.ETag]?.let { put("ETag", normalizer.etag(it)) }
                response.headers[HttpHeaders.RetryAfter]?.let { put("Retry-After", it) }
            }
        val body = response.bodyAsText().takeIf { it.isNotBlank() }?.let { normalizer.body(parseOrText(it)) }
        return Answer(response.status.value, headers, body)
    }

    /** A body that is not JSON is kept as text, so that the comparison names it instead of failing to read it. */
    private fun parseOrText(text: String): JsonElement =
        try {
            Json.parseToJsonElement(text)
        } catch (error: IllegalArgumentException) {
            JsonPrimitive(text)
        }

    private fun difference(
        step: RecordedStep,
        answer: Answer,
    ): String? {
        val recorded = step.answer
        if (answer.status !=
            recorded.status
        ) {
            return "status ${answer.status}, recorded ${recorded.status}: ${answer.body}"
        }
        if (answer.headers != recorded.headers) return "headers ${answer.headers}, recorded ${recorded.headers}"
        val body = firstDifference(recorded.body, answer.body)
        return body?.let { "body $it" }
    }

    private companion object {
        val START: Long = Instant.parse("2026-12-02T00:00:00Z").toEpochMilliseconds()
    }
}
