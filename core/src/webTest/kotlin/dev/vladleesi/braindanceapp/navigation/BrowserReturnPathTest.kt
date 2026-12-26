// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import dev.vladleesi.braindanceapp.navigation.BrowserReturnPath.Companion.RETURN_PATH_KEY
import kotlinx.browser.window
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrowserReturnPathTest {
    @AfterTest
    fun cleanUp() {
        window.sessionStorage.clear()
        window.localStorage.clear()
    }

    private fun stored() = window.sessionStorage.getItem(RETURN_PATH_KEY)

    @Test
    fun anAppPageIsSavedInThisTabAndTakenOnce() {
        assertTrue(BrowserReturnPath().save("/games/42"))
        assertEquals("/games/42", stored())
        assertEquals(0, window.localStorage.length, "never in storage that outlives the tab")

        // A new page load reads it.
        assertEquals("/games/42", BrowserReturnPath().take())
        assertNull(stored(), "removed by the read")
        assertNull(BrowserReturnPath().take(), "a second read finds nothing")
    }

    @Test
    fun everyKindOfAppPageIsKeptInItsCanonicalForm() {
        mapOf(
            "/" to "/",
            "/settings" to "/settings",
            "/settings/security" to "/settings/security",
            // A page saved before the change, or by a tab still running the earlier version, returns to its successor.
            "/account" to "/settings/security",
            "/profile" to "/settings",
            "/events" to "/events",
            "/events/3" to "/events/3",
            "/giveaway/2147483647" to "/giveaway/2147483647",
            "/popular" to "/popular",
            "/game/7" to "/games/7",
        ).forEach { (path, canonical) ->
            assertTrue(BrowserReturnPath().save(path), path)
            assertEquals(canonical, BrowserReturnPath().take(), path)
        }
    }

    @Test
    fun anEmptyValueIsNotSavedAndClearsAnEarlierOne() {
        BrowserReturnPath().save("/discover")

        assertFalse(BrowserReturnPath().save(""))

        assertNull(stored())
        assertNull(BrowserReturnPath().take())
    }

    @Test
    fun anOversizedValueIsNotSaved() {
        listOf(
            "/games/" + "1".repeat(100),
            "/" + "a".repeat(5_000),
            "/discover" + "/".repeat(60),
        ).forEach { path ->
            assertFalse(BrowserReturnPath().save(path), path.take(40))
            assertNull(stored(), path.take(40))
        }
    }

    @Test
    fun anAddressThatIsNotAnAppPageIsNotSaved() {
        listOf(
            "/nope",
            "/games/0",
            "/games/-1",
            "/games/abc",
            "/games/99999999999",
            "/games/1?x=1",
            "/games/1#top",
            "/sign-in?complete=1",
            "/account/x",
            "games/1",
            " /games/1",
        ).forEach { path ->
            assertFalse(BrowserReturnPath().save(path), path)
            assertNull(stored(), path)
        }
    }

    @Test
    fun anAbsoluteOrProtocolRelativeUrlIsNotSaved() {
        listOf(
            "https://evil.example/games/1",
            "//evil.example/games/1",
            "/\\evil.example",
            "javascript:alert(1)",
            "data:text/html,x",
        ).forEach { url ->
            assertFalse(BrowserReturnPath().save(url), url)
            assertNull(stored(), url)
        }
    }

    @Test
    fun aValueWrittenByAnythingElseIsCheckedOnTheWayOutAndRemoved() {
        listOf(
            "",
            "https://evil.example/",
            "//evil.example/games/1",
            "/nope",
            "/games/1?x=1",
            "/" + "a".repeat(5_000),
        ).forEach { value ->
            window.sessionStorage.setItem(RETURN_PATH_KEY, value)

            assertNull(BrowserReturnPath().take(), value.take(40))
            assertNull(stored(), "removed: ${value.take(40)}")
        }
    }

    @Test
    fun clearForgetsTheSavedPage() {
        BrowserReturnPath().save("/settings")

        BrowserReturnPath().clear()

        assertNull(BrowserReturnPath().take())
    }
}
