// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import kotlin.test.Test
import kotlin.test.assertEquals

/** The theme as the Android actual keeps it, in the file the Library's choice shares. */
class ThemeChoiceAndroidTest {
    @Test
    fun aKeptModeIsReadAndNothingKeptIsTheSystemTheme() {
        assertEquals(ThemeMode.System, themeChoiceIn(FakePreferences()).mode)
        assertEquals(ThemeMode.Dark, themeChoiceIn(FakePreferences(mapOf(THEME_KEY to "dark"))).mode)
        assertEquals(ThemeMode.Light, themeChoiceIn(FakePreferences(mapOf(THEME_KEY to "light"))).mode)
    }

    @Test
    fun aValueThatIsNotTextReadsAsNoChoiceInsteadOfThrowing() {
        for (stored in listOf<Any>(5, true, 1.5f, 3L, setOf("dark"))) {
            val choice = themeChoiceIn(FakePreferences(mapOf(THEME_KEY to stored)))
            assertEquals(ThemeMode.System, choice.mode, "for $stored")
        }
        val withLegacyFlag = FakePreferences(mapOf(THEME_KEY to 5, LIGHT_THEME_KEY to false))
        assertEquals(ThemeMode.Dark, themeChoiceIn(withLegacyFlag).mode, "the legacy flag then decides")
    }

    @Test
    fun aChoiceIsSavedUnderTheKey() {
        val preferences = FakePreferences()
        themeChoiceIn(preferences).choose(ThemeMode.Dark)
        assertEquals(listOf<Pair<String, String?>>(THEME_KEY to "dark"), preferences.writes)
        assertEquals(1, preferences.applies, "the choice is applied, so the tap does not wait for the disk")
        assertEquals(0, preferences.commits)
    }
}
