// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.games.GameKind
import dev.vladleesi.braindanceapp.data.games.Platform
import dev.vladleesi.braindanceapp.data.library.EditionOption
import dev.vladleesi.braindanceapp.ui.game.GameDetails
import dev.vladleesi.braindanceapp.ui.game.PlayTimeLabel
import dev.vladleesi.braindanceapp.ui.game.VersionOption
import dev.vladleesi.braindanceapp.ui.game.VersionSelector

/** What the log of a game takes from its page, for the release the page shows. */
data class LogGame(
    val id: Long,
    val name: String,
    val coverUrl: String,
    /** The release's platforms that have an id and a name. */
    val platforms: List<Platform>,
    /** The game's editions, updates left out. */
    val editions: List<EditionOption>,
    /** The edition or update the page shows, or null on the game's own page. */
    val shownEdition: EditionOption?,
    /** How long the main story takes, or null when it is not known. */
    val mainStoryHours: Long?,
)

fun GameDetails.toLogGame(): LogGame {
    val versions = relations.versions

    fun VersionSelector.edition(option: VersionOption): EditionOption? =
        option.label?.let { EditionOption(option.id.toLong(), it, yearToTellApart(option)) }

    return LogGame(
        id = releaseId.toLong(),
        name = name,
        coverUrl = coverImageUrl,
        platforms =
            releasePlatforms.filter { it.id != null && !it.name.isNullOrBlank() }.distinctBy { it.id },
        editions =
            versions
                ?.options
                ?.filter { it.kind != GameKind.UPDATE }
                ?.mapNotNull { versions.edition(it) }
                .orEmpty(),
        shownEdition =
            selectedVariant?.let { variant ->
                versions?.options?.firstOrNull { it.id == variant.id }?.let { versions.edition(it) }
                    ?: EditionOption(variant.id.toLong(), variant.name)
            } ?: EditionOption(releaseId.toLong(), name).takeIf { isEditionOrUpdate },
        mainStoryHours = playTimes?.estimates?.firstOrNull { it.labelKey == PlayTimeLabel.Main }?.hours,
    )
}
