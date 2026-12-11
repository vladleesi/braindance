// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The share addresses carry the link and its text encoded, and only for links to the web app. */
internal class ShareLinksTest {
    private val share = ShareLinks("https://app.example.com")

    @Test
    fun eachTargetCarriesTheEncodedLinkAndText() {
        val targets = share.targets("https://app.example.com/games/42?a=1&b=2", "Tom & Jerry on Braindance")

        assertEquals(
            listOf(
                ShareTargetKind.Email to
                    "mailto:?subject=Tom%20%26%20Jerry%20on%20Braindance" +
                    "&body=https%3A%2F%2Fapp.example.com%2Fgames%2F42%3Fa%3D1%26b%3D2",
                ShareTargetKind.X to
                    "https://x.com/intent/post?text=Tom%20%26%20Jerry%20on%20Braindance" +
                    "&url=https%3A%2F%2Fapp.example.com%2Fgames%2F42%3Fa%3D1%26b%3D2",
                ShareTargetKind.Bluesky to
                    "https://bsky.app/intent/compose?text=Tom%20%26%20Jerry%20on%20Braindance" +
                    "%20https%3A%2F%2Fapp.example.com%2Fgames%2F42%3Fa%3D1%26b%3D2",
                ShareTargetKind.Reddit to
                    "https://www.reddit.com/submit?url=https%3A%2F%2Fapp.example.com%2Fgames%2F42%3Fa%3D1%26b%3D2" +
                    "&title=Tom%20%26%20Jerry%20on%20Braindance",
            ),
            targets.map { it.kind to it.url },
        )
    }

    @Test
    fun aLinkOutsideTheWebAppHasNoTargets() {
        listOf(
            "https://evil.example/games/42",
            "https://app.example.com.evil.example/games/42",
            "https://app.example.com",
            "javascript:alert(1)",
            "",
        ).forEach { url -> assertTrue(share.targets(url, "Text").isEmpty(), url) }
        assertTrue(ShareLinks("").targets("/games/42", "Text").isEmpty())
    }
}
