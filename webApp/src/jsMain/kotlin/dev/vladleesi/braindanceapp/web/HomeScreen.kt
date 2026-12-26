// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRepo
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.discover.DiscoverViewModel
import dev.vladleesi.braindanceapp.ui.discover.cards
import dev.vladleesi.braindanceapp.ui.discover.year
import dev.vladleesi.braindanceapp.ui.events.EventCardModel
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.ui.home.HomeViewModel
import dev.vladleesi.braindanceapp.ui.home.ReleaseDay
import dev.vladleesi.braindanceapp.ui.home.showReleasingThisWeek
import kotlinx.coroutines.flow.combine
import kotlin.js.JsExport
import kotlin.random.Random

/** A section of Home. */
@JsExport
enum class HomeSection {
    Popular,
    Anticipated,
    Giveaways,
    Events,
    ReleasingThisWeek,
}

/** A section of Discover that loads from the API. */
@JsExport
enum class DiscoverSection {
    TopOfYear,
    AllTime,
}

/**
 * What Home shows. [coverSeed] is the seed the hero picks its three covers by, once Popular and Most anticipated have
 * loaded. TypeScript picks them, since only the web's hero shows them.
 */
@JsExport
class HomeView internal constructor(
    inputs: HomeInputs,
    origins: WebOrigins,
    val coverSeed: Int,
) {
    /** Every game out this week, beyond the ones the shelf shows, or null while the week loads or after it failed. */
    val outThisWeek: Int? = inputs.totals.releases

    /** The days from today through the next six that have games, today first. */
    val releasingThisWeek: Shelf<ReleaseDayView> = inputs.gameSections.releasingThisWeek.toShelf(::ReleaseDayView)

    /** Every free giveaway, beyond the shelf's first page, or null unless the giveaways have loaded. */
    val freeGiveaways: Int? = inputs.totals.giveaways.takeIf { inputs.otherSections.giveaways is SectionState.Success }
    val popular: Shelf<GameCard> = inputs.gameSections.popular.toShelf(GameCardModel::toCard)
    val anticipated: Shelf<GameCard> = inputs.gameSections.anticipated.toShelf(GameCardModel::toCard)
    val giveaways: Shelf<GiveawayCard> = inputs.otherSections.giveaways.toShelf(origins::giveawayCard)
    val events: Shelf<EventCard> = inputs.otherSections.events.toShelf(EventCardModel::toCard)

    /** False when no game releases this week, so the page leaves the section out: Kotlin decides, never the page. */
    val showReleasingThisWeek: Boolean = inputs.gameSections.releasingThisWeek.showReleasingThisWeek()

    /** True from [HomeScreen.refresh] until every section has finished. */
    val refreshing: Boolean = inputs.otherSections.refreshing
}

/** Home's five sections, each loading and failing on its own. */
@JsExport
class HomeScreen internal constructor(
    homeRepo: HomeRepo,
    gamerPowerRepo: GamerPowerRepo,
    private val origins: WebOrigins,
    random: Random = Random.Default,
) {
    // One seed for the page's life: the hero's covers change on the next visit, not while this one is open.
    private val coverSeed = random.nextInt()
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("home") { HomeViewModel(homeRepo, gamerPowerRepo) }
    private val view = DerivedView(currentInputs(), ::toView)

    val state: Observable<HomeView> = view.observable

    init {
        viewModel.load()
        view.follow(
            viewModel.viewModelScope,
            combine(
                combine(viewModel.trendingNow, viewModel.releasingThisWeek, viewModel.mostAnticipated, ::GameSections),
                combine(viewModel.giveaways, viewModel.events, viewModel.isRefreshing, ::OtherSections),
                combine(viewModel.releaseTotal, viewModel.giveawayTotal, ::HomeTotals),
                ::HomeInputs,
            ),
        )
    }

    /**
     * Loads [section] again after it failed. A section that is loading or loaded is left alone, so pressing Try again
     * twice sends one request.
     */
    fun retry(section: HomeSection) {
        if (scope.disposed) return
        when (section) {
            HomeSection.Popular -> if (viewModel.trendingNow.value.failed) viewModel.loadTrendingNow()
            HomeSection.Anticipated -> if (viewModel.mostAnticipated.value.failed) viewModel.loadMostAnticipated()
            HomeSection.Giveaways -> if (viewModel.giveaways.value.failed) viewModel.loadGiveaways()
            HomeSection.Events -> if (viewModel.events.value.failed) viewModel.loadEvents()
            HomeSection.ReleasingThisWeek ->
                if (viewModel.releasingThisWeek.value.failed) viewModel.loadReleasingThisWeek()
        }
    }

    /** Loads every section again. */
    fun refresh() {
        if (!scope.disposed) viewModel.refresh()
    }

    /** The page went to the background: loads still running then are asked for again if they fail after it returns. */
    fun pageHidden() {
        if (!scope.disposed) viewModel.appStopped()
    }

    /** The page is visible again: sections that failed meanwhile load once more. */
    fun pageShown() {
        if (!scope.disposed) viewModel.appResumed()
    }

    fun dispose() = scope.dispose()

    private fun currentInputs() =
        HomeInputs(
            GameSections(
                viewModel.trendingNow.value,
                viewModel.releasingThisWeek.value,
                viewModel.mostAnticipated.value,
            ),
            OtherSections(viewModel.giveaways.value, viewModel.events.value, viewModel.isRefreshing.value),
            HomeTotals(viewModel.releaseTotal.value, viewModel.giveawayTotal.value),
        )

    private fun toView(inputs: HomeInputs): HomeView = HomeView(inputs, origins, coverSeed)
}

/** The sections of games, which `combine` takes a few at a time. */
internal data class GameSections(
    val popular: SectionState<GameCardModel>,
    val releasingThisWeek: SectionState<ReleaseDay>,
    val anticipated: SectionState<GameCardModel>,
)

/**
 * A day of Releasing this week. [date] is an ISO date, such as 2026-12-11, and [weekday] the day's upper-case English
 * name, such as FRIDAY, for TypeScript to write. [games] are the day's first games, most followed first, and [more]
 * counts the rest.
 */
@JsExport
class ReleaseDayView internal constructor(
    day: ReleaseDay,
) {
    val date: String = day.date.toString()
    val weekday: String = day.date.dayOfWeek.name

    /** 0 for today, 1 for tomorrow, and up to 6. */
    val daysFromToday: Int = day.daysFromToday
    val games: Array<GameCard> = day.games.map(GameCardModel::toCard).toTypedArray()
    val more: Int = day.more
    val gameCount: Int = day.gameCount
}

internal data class OtherSections(
    val giveaways: SectionState<GiveawayItemModel>,
    val events: SectionState<EventCardModel>,
    val refreshing: Boolean,
)

internal data class HomeInputs(
    val gameSections: GameSections,
    val otherSections: OtherSections,
    val totals: HomeTotals,
)

/** The totals behind the hero's counts, which the shelves cap. */
internal data class HomeTotals(
    val releases: Int?,
    val giveaways: Int?,
)

internal val SectionState<*>.failed: Boolean get() = this is SectionState.Error

/**
 * What Discover shows besides search: the top games of the year and Popular of all time. [topGamesYear] is the year of
 * the top games once they have loaded, for the section's title, else null.
 */
@JsExport
class DiscoverView internal constructor(
    val topOfYear: Shelf<GameCard>,
    val topGamesYear: Int?,
    val allTime: Shelf<GameCard>,
)

/** Discover's two sections of games. They load when Discover opens, and Home never loads them. */
@JsExport
class DiscoverScreen internal constructor(
    homeRepo: HomeRepo,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("discover") { DiscoverViewModel(homeRepo) }
    private val view =
        DerivedView(viewModel.topOfYear.value to viewModel.allTime.value) { (topGames, allTime) ->
            DiscoverView(
                topGames.cards().toShelf(GameCardModel::toCard),
                topGames.year(),
                allTime.toShelf(GameCardModel::toCard),
            )
        }

    val state: Observable<DiscoverView> = view.observable

    init {
        viewModel.load()
        view.follow(viewModel.viewModelScope, combine(viewModel.topOfYear, viewModel.allTime, ::Pair))
    }

    /** Loads [section] again after it failed. A section that is loading or loaded is left alone. */
    fun retry(section: DiscoverSection) {
        if (scope.disposed) return
        when (section) {
            DiscoverSection.TopOfYear -> if (viewModel.topOfYear.value.failed) viewModel.loadTopOfYear()
            DiscoverSection.AllTime -> if (viewModel.allTime.value.failed) viewModel.loadAllTime()
        }
    }

    /** The page went to the background: loads still running then are asked for again if they fail after it returns. */
    fun pageHidden() {
        if (!scope.disposed) viewModel.appStopped()
    }

    /** The page is visible again: sections that failed meanwhile load once more. */
    fun pageShown() {
        if (!scope.disposed) viewModel.appResumed()
    }

    fun dispose() = scope.dispose()
}
