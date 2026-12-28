// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import dev.vladleesi.braindanceapp.ui.common.GameCardModel

/**
 * One of the covers on Home's banner. [isAnticipated] says it comes from Most anticipated and not from Popular, and
 * [rank] is its place in that whole list, from 1, counted before games without a cover were left out.
 */
data class HomeBannerCover(
    val game: GameCardModel,
    val isAnticipated: Boolean,
    val rank: Int,
)
