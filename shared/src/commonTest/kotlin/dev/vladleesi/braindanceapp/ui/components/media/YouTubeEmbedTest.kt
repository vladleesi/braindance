// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components.media

import dev.vladleesi.braindanceapp.ui.game.GameMedia
import dev.vladleesi.braindanceapp.ui.game.webEmbedUrl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class YouTubeEmbedTest {
    private val video = GameMedia.YouTubeVideo("yowv6_rspoM")

    @Test
    fun theWebEmbedIsThePrivacyEnhancedPlayerTalkingOnlyToTheAppsOrigin() {
        assertEquals(
            "https://www.youtube-nocookie.com/embed/yowv6_rspoM?autoplay=1&rel=0&playsinline=1&enablejsapi=1" +
                "&origin=https%3A%2F%2Fbraindancegg.com",
            video.webEmbedUrl("https://braindancegg.com"),
        )
    }

    @Test
    fun thePlayerPageLoadsOnlyYouTubesApiAndPrivacyEnhancedPlayer() {
        val page = video.playerPageHtml()

        assertTrue("videoId: 'yowv6_rspoM'" in page)
        assertTrue("host: 'https://www.youtube-nocookie.com'" in page)
        assertTrue(
            "default-src 'none'; script-src 'unsafe-inline' https://www.youtube.com; " +
                "frame-src https://www.youtube-nocookie.com" in page,
        )
        // YouTube's own fullscreen needs native support the web views lack.
        assertTrue("fs: 0" in page)
        val hosts = Regex("""https://[a-z0-9.-]+""").findAll(page).map { it.value }.toSet()
        assertEquals(setOf("https://www.youtube.com", "https://www.youtube-nocookie.com"), hosts)
    }

    @Test
    fun thePlayerPageSignalsAFailureOnceThroughItsErrorAddress() {
        val page = video.playerPageHtml()

        assertTrue("onError: braindanceFail" in page, "a video YouTube cannot play here")
        assertTrue(
            """src="https://www.youtube.com/iframe_api" onerror="braindanceFail()"""" in page,
            "YouTube unreachable",
        )
        assertTrue("window.location.href = 'braindance-player:error'" in page)
        assertTrue("if (braindanceFailed) return;" in page, "reported once")
        // The app reads nothing back from the page: no polling hook and no bridge to call.
        assertFalse("webkit.messageHandlers" in page || "postMessage" in page)
    }
}
