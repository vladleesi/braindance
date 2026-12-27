// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.giveaways

import dev.vladleesi.braindanceapp.data.giveaways.GiveawayResponse
import dev.vladleesi.braindanceapp.utils.ParentPlatformType
import dev.vladleesi.braindanceapp.utils.daysUntilEnd
import dev.vladleesi.braindanceapp.utils.formatDaysUntilEnd
import dev.vladleesi.braindanceapp.utils.giveawayPlatforms
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

data class GiveawayItemModel(
    val id: Int,
    val image: String,
    val title: String,
    val worth: String,
    val endDate: String,
    val platforms: List<ParentPlatformType>,
    val type: String,
    /** Whether it ends on tomorrow's calendar day, which a card marks. Read it here, not from [endDate]'s text. */
    val endsTomorrow: Boolean = false,
)

/** Maps a giveaway to its card, or null without an ID, since such a card cannot be opened. */
internal fun GiveawayResponse.toGiveawayItemModel(
    clock: Clock = Clock.System,
    zone: TimeZone = TimeZone.currentSystemDefault(),
): GiveawayItemModel? {
    val id = id ?: return null
    // Read once, so the label and the flag cannot disagree when the clock crosses midnight between them.
    val daysUntilEnd = endDate?.daysUntilEnd(clock, zone)
    return GiveawayItemModel(
        id = id,
        title = title.orEmpty(),
        image = image.orEmpty(),
        worth = worth.takeIf { it != "N/A" }.orEmpty(),
        endDate = daysUntilEnd?.formatDaysUntilEnd().orEmpty(),
        platforms = platforms?.giveawayPlatforms().orEmpty(),
        type = type.orEmpty(),
        endsTomorrow = daysUntilEnd == 1,
    )
}
