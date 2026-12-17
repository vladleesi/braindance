// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/**
 * The app's main journeys on a device: start, app links, and a recreated activity. They read the fixture data and
 * open links to a placeholder web app, so they need a build made with the flags in [FLAGS].
 */
@RunWith(AndroidJUnit4::class)
class AppJourneyTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)

    @Before
    fun fixturesBuild() {
        val message = "These journeys need a build made with $FLAGS (see docs/development.md#validation)"
        assertEquals(message, FIXTURES_API, BuildConfig.API_BASE_URL)
        assertEquals(message, WEB_ORIGIN, BuildConfig.WEB_APP_ORIGIN)
    }

    @Test
    fun aColdStartShowsHomeWithItsCovers() {
        ActivityScenario.launch(MainActivity::class.java).use {
            await(home)
            // On a tall, dense screen the hero fills the first page, and the list composes only what is on screen.
            val cover = By.desc("Image: $GAME_NAME")
            val list = device.findObject(By.scrollable(true))
            assertTrue("Not shown: $cover", list.scrollUntil(Direction.DOWN, Until.findObject(cover)) != null)
        }
    }

    @Test
    fun anAppLinkOpensItsGameOnTopOfHome() {
        ActivityScenario.launch<MainActivity>(link("$WEB_ORIGIN/games/$GAME_ID")).use {
            await(game)
            device.pressBack()
            await(home)
        }
    }

    @Test
    fun aLinkToAnotherSiteOrAnInvalidIdOpensNothing() {
        for (url in listOf("https://other.example.test/games/$GAME_ID", "$WEB_ORIGIN/games/00$GAME_ID")) {
            ActivityScenario.launch<MainActivity>(link(url)).use {
                await(home)
                assertFalse("$url opened a game", device.wait(Until.hasObject(game), NOTHING_OPENS_MILLIS))
            }
        }
    }

    @Test
    fun aRecreatedActivityKeepsTheOpenGame() {
        ActivityScenario.launch<MainActivity>(link("$WEB_ORIGIN/games/$GAME_ID")).use { scenario ->
            await(game)
            scenario.recreate()
            await(game)
            device.pressBack()
            await(home)
        }
    }

    private fun link(url: String) =
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).setClass(instrumentation.targetContext, MainActivity::class.java)

    private fun await(selector: BySelector) {
        if (!device.wait(Until.hasObject(selector), CONTENT_TIMEOUT_MILLIS)) fail("Not shown: $selector. ${screen()}")
    }

    // The app in front and the first labels on screen, to tell a slow start from a dialog or a crash.
    private fun screen(): String {
        val hierarchy = ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
        val labels =
            LABEL
                .findAll(hierarchy)
                .map { it.groupValues[1] }
                .distinct()
                .take(SHOWN_LABELS)
        return "In front: ${device.currentPackageName}, showing: ${labels.joinToString(" | ")}"
    }

    private companion object {
        const val FLAGS = "-PAPI_FIXTURES=true -PSTAGING_WEB_APP_URL=https://app.example.test"
        const val FIXTURES_API = "https://fixtures.invalid"
        const val WEB_ORIGIN = "https://app.example.test"

        // The first game of the fixture data (core/src/apiFixtures).
        const val GAME_ID = 101
        const val GAME_NAME = "Sample Game One"
        const val CONTENT_TIMEOUT_MILLIS = 15_000L
        const val NOTHING_OPENS_MILLIS = 2_000L
        const val SHOWN_LABELS = 30
        val LABEL = Regex("""(?:text|content-desc)="([^"]+)"""")

        val home: BySelector = By.text("Discover your next obsession.")
        val game: BySelector = By.desc("Share $GAME_NAME")
    }
}
