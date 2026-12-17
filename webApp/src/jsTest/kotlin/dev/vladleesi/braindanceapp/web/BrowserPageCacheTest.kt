// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.events.Event
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The browser's own page cache service, driven with the events a browser sends. */
internal class BrowserPageCacheTest {
    private val calls = mutableListOf<String>()

    @AfterTest
    fun showThePage() = BrowserPageCache.setHidden(false)

    private fun transition(
        type: String,
        persisted: Boolean,
    ): Event = js("new PageTransitionEvent(type, { persisted: persisted })").unsafeCast<Event>()

    private fun listen() =
        BrowserPageCache.listen(
            onHide = { calls += "hide persisted=$it" },
            onShow = { calls += "show persisted=$it" },
            onResume = { calls += "resume" },
        )

    @Test
    fun itPassesOnPagehideAndPageshowWithWhetherThePageIsKept() {
        val stop = listen()
        window.dispatchEvent(transition("pagehide", persisted = true))
        window.dispatchEvent(transition("pageshow", persisted = false))
        assertEquals(listOf("hide persisted=true", "show persisted=false"), calls)
        stop()
    }

    @Test
    fun itSaysResumeWhenThePageBecomesVisibleOrTakesFocus() {
        val stop = listen()
        document.dispatchEvent(Event("visibilitychange"))
        window.dispatchEvent(Event("focus"))
        assertEquals(listOf("resume", "resume"), calls)
        stop()
    }

    @Test
    fun aPageThatBecomesHiddenIsNotAResume() {
        val stop = listen()
        js("Object.defineProperty(document, 'visibilityState', { value: 'hidden', configurable: true })")
        try {
            document.dispatchEvent(Event("visibilitychange"))
        } finally {
            js("delete document.visibilityState")
        }
        assertEquals(emptyList(), calls)
        stop()
    }

    @Test
    fun stoppingRemovesEveryListener() {
        listen()()
        window.dispatchEvent(transition("pagehide", persisted = true))
        window.dispatchEvent(transition("pageshow", persisted = true))
        document.dispatchEvent(Event("visibilitychange"))
        window.dispatchEvent(Event("focus"))
        assertEquals(emptyList(), calls)
    }

    @Test
    fun hidingSetsTheVisibilityThroughCssomAndShowingLeavesNoStyleAttribute() {
        val root = document.documentElement ?: error("no root element")
        BrowserPageCache.setHidden(true)
        assertEquals("hidden", window.getComputedStyle(root).visibility)
        BrowserPageCache.setHidden(false)
        assertEquals("visible", window.getComputedStyle(root).visibility)
        assertNull(root.getAttribute("style"), "no empty style attribute is left behind")
    }
}
