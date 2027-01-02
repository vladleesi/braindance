// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.games.Platform
import kotlin.test.Test
import kotlin.test.assertEquals

class AchievementWordsTest {
    @Test
    fun aPlayStationGameHasAPlatinumAndEveryOtherAllItsAchievements() {
        assertEquals(AchievementWord.Platinum, AchievementWords.forPlatform(Platform(167, "PlayStation 5")))
        assertEquals(AchievementWord.Platinum, AchievementWords.forPlatform(Platform(46, "PlayStation Vita")))
        assertEquals(
            AchievementWord.AllAchievements,
            AchievementWords.forPlatform(Platform(6, "PC (Microsoft Windows)")),
        )
        assertEquals(AchievementWord.AllAchievements, AchievementWords.forPlatform(null))
    }
}
