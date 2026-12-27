// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import platform.Foundation.NSUserDefaults
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The choice as the iPhone keeps it (criterion 25): in the user defaults, read at the start, and never crashing. */
@OptIn(ExperimentalTestApi::class)
class LibraryViewChoiceDefaultsTest {
    private val defaults = NSUserDefaults.standardUserDefaults

    @BeforeTest
    fun clear() = defaults.removeObjectForKey(LIBRARY_VIEW_KEY)

    @AfterTest
    fun tidy() = defaults.removeObjectForKey(LIBRARY_VIEW_KEY)

    /** One start of the app: a fresh read of what the device kept. */
    private fun ComposeUiTest.start(): LibraryViewChoice {
        lateinit var choice: LibraryViewChoice
        setContent { choice = rememberLibraryViewChoice() }
        waitForIdle()
        return choice
    }

    @Test
    fun nothingKeptReadsAsTheGrid() =
        runComposeUiTest {
            assertEquals(LibraryViewMode.Grid, start().mode)
        }

    @Test
    fun aListKeptReadsAsTheList() =
        runComposeUiTest {
            defaults.setObject("list", forKey = LIBRARY_VIEW_KEY)
            assertEquals(LibraryViewMode.List, start().mode)
        }

    @Test
    fun aValueNoVersionWroteReadsAsTheGridAndDoesNotCrash() =
        runComposeUiTest {
            for (unknown in listOf("table", "", "List", "grid ", "0")) {
                defaults.setObject(unknown, forKey = LIBRARY_VIEW_KEY)
                assertEquals(LibraryViewMode.Grid, start().mode, "for \"$unknown\"")
            }
            defaults.setInteger(7, forKey = LIBRARY_VIEW_KEY)
            assertEquals(LibraryViewMode.Grid, start().mode, "for a number")
            defaults.setBool(true, forKey = LIBRARY_VIEW_KEY)
            assertEquals(LibraryViewMode.Grid, start().mode, "for a flag")
        }

    @Test
    fun aChoiceIsKeptUnderTheWebsKeyAndASecondStartReadsIt() =
        runComposeUiTest {
            val first = start()
            first.choose(LibraryViewMode.List)
            assertEquals("list", defaults.stringForKey("braindance.libraryView"))
            assertEquals(LibraryViewMode.List, start().mode, "after a restart")
            first.choose(LibraryViewMode.Grid)
            assertEquals("grid", defaults.stringForKey("braindance.libraryView"))
            assertEquals(LibraryViewMode.Grid, start().mode)
        }
}
