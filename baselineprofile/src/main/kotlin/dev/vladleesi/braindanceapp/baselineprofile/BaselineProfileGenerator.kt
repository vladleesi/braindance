// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code paths of a cold start, of browsing Home and a section's full list, of Discover's shelves and the
 * full list behind them, and of searching games on Discover, which the release build then precompiles. The journeys
 * wait for live data, so run them with the backend reachable. The two journeys that go further down a screen than the
 * first fling fail loudly when what they look for never shows, because a profile recorded without it would miss the
 * path silently.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startupAndBrowseHome() =
        rule.collect(packageName = PACKAGE_NAME, includeInStartupProfile = true) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.hasObject(By.scrollable(true)), CONTENT_TIMEOUT_MILLIS)
            // Vertical scrolling renders every Home carousel and their image cards. The first scrollable is the Home
            // list; it is looked up again before each fling, because a reference to a Compose accessibility node can
            // go stale once the list has scrolled.
            for (direction in listOf(Direction.DOWN, Direction.UP)) {
                val home = device.findObject(By.scrollable(true)) ?: return@collect
                home.fling(direction)
                device.waitForIdle()
            }
        }

    @Test
    fun browseFullList() =
        rule.collect(packageName = PACKAGE_NAME) {
            pressHome()
            startActivityAndWait()
            // See all names its section; the first one opens Popular Right Now.
            device.wait(Until.findObject(By.descStartsWith(SEE_ALL_PREFIX)), CONTENT_TIMEOUT_MILLIS)?.click()
                ?: return@collect
            device.wait(Until.hasObject(By.descStartsWith(COVER_DESCRIPTION_PREFIX)), CONTENT_TIMEOUT_MILLIS)
            // Scrolling renders list cards and loads further pages; the grid is looked up again before each fling.
            for (direction in listOf(Direction.DOWN, Direction.DOWN, Direction.UP)) {
                val list = device.findObject(By.scrollable(true)) ?: return@collect
                list.fling(direction)
                device.waitForIdle()
            }
        }

    @Test
    fun browseGamingEvents() =
        rule.collect(packageName = PACKAGE_NAME) {
            pressHome()
            startActivityAndWait()
            val description = SEE_ALL_PREFIX + "Gaming events"
            val seeAllSelector = By.desc(description)
            device.wait(Until.hasObject(By.scrollable(true)), CONTENT_TIMEOUT_MILLIS)
            repeat(MAX_SHELF_SCROLLS) {
                if (!device.hasObject(seeAllSelector)) {
                    device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, VIEWPORT_FRACTION)
                }
            }
            val seeAllButton =
                device.findObject(seeAllSelector)
                    ?: error("Home never showed \"$description\" in $MAX_SHELF_SCROLLS scrolls")
            seeAllButton.click()
            device.wait(Until.findObject(By.desc("Button: Back")), CONTENT_TIMEOUT_MILLIS)
        }

    @Test
    fun browseDiscoverShelves() =
        rule.collect(packageName = PACKAGE_NAME) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.findObject(By.text(DISCOVER_LABEL)), CONTENT_TIMEOUT_MILLIS)?.click()
                ?: error("The $DISCOVER_LABEL tab never showed")
            // The shelves hold the screen's cover cards; they replace their placeholders once both have loaded.
            device.wait(Until.hasObject(By.descStartsWith(COVER_DESCRIPTION_PREFIX)), CONTENT_TIMEOUT_MILLIS)
            val description = SEE_ALL_PREFIX + "Popular of all time"
            val seeAllSelector = By.desc(description)
            repeat(MAX_SHELF_SCROLLS) {
                if (!device.hasObject(seeAllSelector)) {
                    device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, VIEWPORT_FRACTION)
                }
            }
            val seeAllButton =
                device.findObject(seeAllSelector)
                    ?: error("Discover never showed \"$description\" in $MAX_SHELF_SCROLLS scrolls")
            seeAllButton.click()
            // The list's cards describe their covers, and a back button leaves it.
            device.wait(Until.hasObject(By.desc("Button: Back")), CONTENT_TIMEOUT_MILLIS)
            device.wait(Until.hasObject(By.descStartsWith(COVER_DESCRIPTION_PREFIX)), CONTENT_TIMEOUT_MILLIS)
            for (direction in listOf(Direction.DOWN, Direction.UP)) {
                val list = device.findObject(By.scrollable(true)) ?: return@collect
                list.fling(direction)
                device.waitForIdle()
            }
        }

    @Test
    fun searchGames() =
        rule.collect(packageName = PACKAGE_NAME) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.findObject(By.text(DISCOVER_LABEL)), CONTENT_TIMEOUT_MILLIS)?.click() ?: return@collect
            // Compose exposes the search field as the screen's only EditText.
            val field =
                device.wait(Until.findObject(By.clazz(EDIT_TEXT_CLASS)), CONTENT_TIMEOUT_MILLIS) ?: return@collect
            field.text = SEARCH_QUERY
            // Result cards describe their covers; they replace the placeholders once the search has answered.
            device.wait(Until.hasObject(By.descStartsWith(COVER_DESCRIPTION_PREFIX)), CONTENT_TIMEOUT_MILLIS)
            // Scrolling renders result cards and loads further pages; the grid is looked up again before each fling.
            for (direction in listOf(Direction.DOWN, Direction.DOWN, Direction.UP)) {
                val results = device.findObject(By.scrollable(true)) ?: return@collect
                results.fling(direction)
                device.waitForIdle()
            }
        }

    private companion object {
        // Home holds four shelves above its events, and Discover two above Popular of all time.
        const val MAX_SHELF_SCROLLS = 6
        const val VIEWPORT_FRACTION = 0.8f
        const val PACKAGE_NAME = "dev.vladleesi.braindanceapp"
        const val CONTENT_TIMEOUT_MILLIS = 15_000L
        const val DISCOVER_LABEL = "Discover"
        const val SEE_ALL_PREFIX = "See all "
        const val EDIT_TEXT_CLASS = "android.widget.EditText"

        // A broad title with many results, so the journey pages through them.
        const val SEARCH_QUERY = "mario"
        const val COVER_DESCRIPTION_PREFIX = "Image: "
    }
}
