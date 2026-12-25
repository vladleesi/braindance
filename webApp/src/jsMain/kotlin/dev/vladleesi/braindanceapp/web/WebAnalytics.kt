// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.analytics.AnalyticsChoice
import dev.vladleesi.braindanceapp.analytics.AnalyticsGate
import dev.vladleesi.braindanceapp.analytics.countedName
import dev.vladleesi.braindanceapp.analytics.countedPath
import kotlin.js.JsExport
import kotlin.time.Clock

/**
 * What the page's visit counting asks of the shared code: what a stored answer means today, the word to store for a
 * new one, the events the sign-in, library and search report, and how a page is counted. It holds no rule of its own.
 * Counting is the page's own business (the script, its cookies and its order of commands), and TypeScript never names
 * a shared event: it passes on the name it is given.
 */
@JsExport
class WebAnalytics internal constructor(
    private val gate: AnalyticsGate,
    private val clock: Clock = Clock.System,
) {
    /** After how many months a No thanks asks again, which the box and the privacy policy say in words. */
    val denyLastsMonths: Int = AnalyticsChoice.DENY_LASTS_MONTHS

    /** After how many months an Allow asks again. */
    val allowLastsMonths: Int = AnalyticsChoice.ALLOW_LASTS_MONTHS

    /** What [storedChoice] says today: true for Allow, false for No thanks, or null to ask the question. */
    fun isAllowed(storedChoice: String?): Boolean? = AnalyticsChoice.isAllowed(storedChoice, clock.now())

    /** The UTC day, as `2026-12-26`, on which the answer in [storedChoice] was given, or null when it asks. */
    fun answeredOn(storedChoice: String?): String? = AnalyticsChoice.answeredOn(storedChoice, clock.now())

    /** The word to store for an answer given now. */
    fun choiceToStore(isAllowed: Boolean): String = AnalyticsChoice.toStore(isAllowed, clock.now())

    /**
     * Hands each event that happens from now on to [listener], until [stop]. The listener must not throw: it runs
     * inside the sign-in, the save or the search that reports.
     */
    fun start(listener: (name: String, parameters: Array<EventParameter>) -> Unit) {
        gate.open { event ->
            listener(event.name, event.parameters.map { (name, value) -> EventParameter(name, value) }.toTypedArray())
        }
    }

    /** Drops every event from now on. An event that happens while dropped is never sent later. */
    fun stop() = gate.close()

    /** How [page] is counted, or null for a page that has no address. */
    fun page(page: PageRef): CountedPageView? =
        page.toAppPage()?.let { appPage -> CountedPageView(appPage.countedName, appPage.countedPath()) }
}
