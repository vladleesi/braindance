// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

/**
 * Sample images of a build with API fixtures. The fixtures name their images on `fixtures.invalid`, which never
 * resolves, and their videos by made-up YouTube IDs, whose stills YouTube does not have. The browser loads images
 * itself rather than through the fixture engine. So a fixture build shows each as a solid colour drawn in a `data:`
 * URL, which only a fixture build's content security policy allows, and asks no other host for any of them. Any other
 * build leaves every address as it is.
 */
internal object FixtureImages {
    /** On for the page when the app starts with the fixture API; tests that start an app set it the same way. */
    var enabled: Boolean = false
        private set

    fun configure(apiBaseUrl: String) {
        enabled = apiBaseUrl.trimEnd('/') == FIXTURES_BASE_URL
    }

    /** A solid image for a sample image [url] when fixtures are on, or null for any other address. */
    fun dataUrlOrNull(url: String): String? {
        if (!enabled || !url.startsWith("$FIXTURES_BASE_URL/")) return null
        val number =
            SampleNumber
                .find(url)
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull() ?: 0
        return solid(number)
    }

    /** A solid image for the still of the video [youTubeId] when fixtures are on, or null in any other build. */
    fun videoStillOrNull(youTubeId: String): String? {
        if (!enabled) return null
        return solid(youTubeId.filter(Char::isDigit).takeLast(VIDEO_NUMBER_DIGITS).toIntOrNull() ?: 0)
    }

    private fun solid(number: Int): String {
        val colour = Colours[number % Colours.size]
        return "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 3 4' " +
            "preserveAspectRatio='none'%3E%3Crect width='3' height='4' fill='%23$colour'/%3E%3C/svg%3E"
    }

    // Must match API_FIXTURES_BASE_URL in core/src/apiFixtures.
    private const val FIXTURES_BASE_URL = "https://fixtures.invalid"
    private const val VIDEO_NUMBER_DIGITS = 2
    private val SampleNumber = Regex("""-(\d+)\.(?:jpg|png|webp)$""")
    private val Colours = listOf("3b4a6b", "6b3b5a", "3b6b5e", "6b5a3b", "4a3b6b", "5e6b3b")
}
