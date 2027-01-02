// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.events.EventCardModel
import dev.vladleesi.braindanceapp.ui.events.EventStatus
import kotlin.random.Random

private const val BANNER_COVERS = 3
private const val POPULAR_COVERS = 2

/**
 * What Home's banner shows on Android and iOS once every section has answered: up to three covers, and the counts of
 * "On Braindance today", each null when its section failed. The web has the same rules in TypeScript
 * (`webApp/src/app/components/browse/heroModel.ts`), so change both.
 */
data class HomeBanner(
    val covers: List<HomeBannerCover>,
    val outThisWeek: Int?,
    val freeGiveaways: Int?,
    val liveEvents: Int?,
) {
    companion object {
        /**
         * The banner for these sections, or null while one of them loads. [coverSeed] picks the covers, so they hold
         * still while the page lives and another visit shows others.
         */
        @Suppress("LongParameterList")
        fun from(
            popular: SectionState<GameCardModel>,
            anticipated: SectionState<GameCardModel>,
            week: SectionState<ReleaseDay>,
            giveaways: SectionState<*>,
            events: SectionState<EventCardModel>,
            giveawayTotal: Int?,
            coverSeed: Int,
        ): HomeBanner? {
            if (listOf(popular, anticipated, week, giveaways, events).any { it == SectionState.Loading }) return null
            return HomeBanner(
                covers = pickCovers(popular.itemsOrEmpty(), anticipated.itemsOrEmpty(), coverSeed),
                outThisWeek = (week as? SectionState.Success)?.items?.sumOf { it.gameCount },
                // The total of the last good load outlives a failed one, whose shelf shows an error.
                freeGiveaways = giveawayTotal.takeIf { giveaways is SectionState.Success },
                liveEvents = (events as? SectionState.Success)?.items?.count { it.status == EventStatus.LIVE },
            )
        }

        /**
         * Two covers from [popular], then one from [anticipated], each game once and only games with a cover. A list
         * too short for its share leaves the rest to the other one. The picks show Popular first and each list in
         * rank order.
         */
        internal fun pickCovers(
            popular: List<GameCardModel>,
            anticipated: List<GameCardModel>,
            seed: Int,
        ): List<HomeBannerCover> {
            val random = Random(seed)
            val popularOrder = popular.ranked(isAnticipated = false).shuffled(random)
            val anticipatedOrder = anticipated.ranked(isAnticipated = true).shuffled(random)
            val picked = popularOrder.take(POPULAR_COVERS).toMutableList()
            for (cover in anticipatedOrder + popularOrder) {
                if (picked.size < BANNER_COVERS && picked.none { it.game.id == cover.game.id }) picked += cover
            }
            return picked.sortedWith(compareBy(HomeBannerCover::isAnticipated, HomeBannerCover::rank))
        }

        /** The games with a cover and their places. A game the list repeats keeps its first place. */
        private fun List<GameCardModel>.ranked(isAnticipated: Boolean): List<HomeBannerCover> =
            mapIndexed { index, game -> HomeBannerCover(game, isAnticipated, rank = index + 1) }
                .distinctBy { it.game.id }
                .filter { it.game.backgroundImageUrl.isNotBlank() }

        private fun <T> SectionState<T>.itemsOrEmpty(): List<T> = (this as? SectionState.Success)?.items.orEmpty()
    }
}
