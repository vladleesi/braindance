// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.analytics.AnalyticsChoice
import dev.vladleesi.braindanceapp.analytics.AnalyticsEvent
import dev.vladleesi.braindanceapp.analytics.AnalyticsGate
import dev.vladleesi.braindanceapp.analytics.LinkDestination
import dev.vladleesi.braindanceapp.analytics.ShareContent
import dev.vladleesi.braindanceapp.analytics.ShareMethod
import dev.vladleesi.braindanceapp.analytics.countedName
import dev.vladleesi.braindanceapp.analytics.countedPath
import dev.vladleesi.braindanceapp.navigation.appLinkPage
import kotlin.js.JsExport
import kotlin.time.Clock

/**
 * What the page's visit counting asks of the shared code: what a stored answer means today, the word to store for a
 * new one, the events the sign-in, library, search and profile report, what a share or an opened link means, and how
 * a page is counted. It holds no rule of its own. Counting is the page's own business (the script, its cookies and its
 * order of commands), and TypeScript never names a shared event: it passes on the name it is given. [webOrigin] is the
 * origin of this environment's web app, which decides whether a shared address is ours.
 */
@JsExport
class WebAnalytics internal constructor(
    private val gate: AnalyticsGate,
    private val webOrigin: String,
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
     * Hands each event that happens from now on to [listener], until [stop]. It runs inside the sign-in, the save
     * or the search that reports, so it must be quick. An error it throws is logged and drops that event.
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

    /**
     * A link to one of this web app's pages was shared by [method], one of `sheet`, `copy`, `email`, `x`, `bluesky` or
     * `reddit`. The page calls it only after the share was done. Nothing is reported for another word, for an address
     * that is not one of this app's pages, or for a page that nobody shares.
     */
    fun shared(
        address: String,
        method: String,
    ) {
        val shareMethod = ShareMethod.fromValue(method) ?: return
        val content = appLinkPage(address, webOrigin)?.let(ShareContent::forPage) ?: return
        gate.track(AnalyticsEvent.Share(content, shareMethod))
    }

    /**
     * A link that leaves Braindance was opened. [address] is the link's own `href`. [kind] is the word the page marked
     * the link with when its address comes from an API answer: `giveaway`, `store`, `game_site` or `event`. Any other
     * word is ignored, and then only an address of the project's own counts. Nothing is reported for any other link.
     */
    fun linkOpened(
        address: String,
        kind: String?,
    ) {
        val destination = LinkDestination.ofMarked(kind) ?: LinkDestination.ofProjectAddress(address) ?: return
        gate.track(AnalyticsEvent.OpenLink(destination))
    }
}
