// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The events against docs/analytics.md, which the browser journeys and the analytics-qa skill check every sent event
 * with. The build passes the file's path as a system property.
 */
class AnalyticsDocumentTest {
    private val document = File(assertNotNull(System.getProperty("analyticsDocFile"))).readLines()

    /** Every event with every value it can have. */
    private val events: List<AnalyticsEvent> =
        LoginMethod.entries.flatMap { listOf(AnalyticsEvent.SignUp(it), AnalyticsEvent.Login(it)) } +
            LibraryStatus.entries.map(AnalyticsEvent::LibraryAdd) +
            listOf(1, 10, 100, 1000).map { AnalyticsEvent.LibraryImport("picks", it) } +
            listOf("paste", "file").map { AnalyticsEvent.LibraryImport(it, 1) } +
            ResultRange.entries.map(AnalyticsEvent::Search) +
            ShareContent.entries.flatMap { content -> ShareMethod.entries.map { AnalyticsEvent.Share(content, it) } } +
            LinkDestination.entries.map(AnalyticsEvent::OpenLink) +
            AnalyticsEvent.ListCreate() +
            PublicContent.entries.map(AnalyticsEvent::MakePublic)

    @Test
    fun theDocumentListsExactlyTheEventsTheirParametersAndTheirValues() {
        val classes = AnalyticsEvent::class.java.declaredClasses.filter { it.superclass == AnalyticsEvent::class.java }
        assertEquals(classes.toSet(), events.map { it.javaClass }.toSet(), "a new event needs its line above")

        val sent =
            events.groupBy { it.name }.mapValues { (_, sameName) ->
                sameName
                    .flatMap { it.parameters.entries }
                    .groupBy(
                        { it.key },
                        { it.value },
                    ).mapValues { it.value.toSet() }
            }
        assertEquals(sent, documented())
    }

    private fun documented(): Map<String, Map<String, Set<String>>> {
        val values = rows("Parameter").map { (names, values) -> quoted(names) to quoted(values).toSet() }
        return rows("Event")
            .associate { cells -> quoted(cells[0]).single() to quoted(cells[2]) }
            // The page's own event is no class here: each platform counts its pages.
            .minus("page_view")
            .mapValues { (event, parameters) ->
                parameters.associateWith { parameter ->
                    values
                        .single { (names, _) -> names.first() == parameter && (names.size == 1 || event in names) }
                        .second
                }
            }
    }

    /** The cells of the table whose first header is [header]. */
    private fun rows(header: String): List<List<String>> =
        document
            .dropWhile { !it.startsWith("| $header |") }
            .takeWhile { it.startsWith("|") }
            .drop(2)
            .map { line -> line.trim('|').split("|") }

    private fun quoted(cell: String): List<String> = Regex("`([^`]+)`").findAll(cell).map { it.groupValues[1] }.toList()
}
