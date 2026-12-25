// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.giveaways

import dev.vladleesi.braindanceapp.data.giveaways.GiveawayResponse
import dev.vladleesi.braindanceapp.utils.ParentPlatformType
import dev.vladleesi.braindanceapp.utils.formatEndDate
import dev.vladleesi.braindanceapp.utils.giveawayPlatforms

data class GiveawayItemModel(
    val id: Int,
    val image: String,
    val title: String,
    val worth: String,
    val endDate: String,
    val platforms: List<ParentPlatformType>,
    val type: String,
)

/** Maps a giveaway to its card, or null without an ID, since such a card cannot be opened. */
internal fun GiveawayResponse.toGiveawayItemModel(): GiveawayItemModel? {
    val id = id ?: return null
    return GiveawayItemModel(
        id = id,
        title = title.orEmpty(),
        image = image.orEmpty(),
        worth = worth.takeIf { it != "N/A" }.orEmpty(),
        endDate = endDate?.formatEndDate().orEmpty(),
        platforms = platforms?.giveawayPlatforms().orEmpty(),
        type = type.orEmpty(),
    )
}
