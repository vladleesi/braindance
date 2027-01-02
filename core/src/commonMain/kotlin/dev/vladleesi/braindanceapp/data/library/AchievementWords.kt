// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.games.Platform
import dev.vladleesi.braindanceapp.utils.ParentPlatformType
import dev.vladleesi.braindanceapp.utils.parentPlatformType

object AchievementWords {
    /** The word for a game played on [platform], or on one that is not set. */
    fun forPlatform(platform: Platform?): AchievementWord =
        if (platform?.parentPlatformType() == ParentPlatformType.PlayStation) {
            AchievementWord.Platinum
        } else {
            AchievementWord.AllAchievements
        }
}
