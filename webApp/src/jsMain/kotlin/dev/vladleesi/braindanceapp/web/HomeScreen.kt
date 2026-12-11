// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.repository.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.repository.HomeRepo
import dev.vladleesi.braindanceapp.ui.components.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.DiscoverViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.HomeViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.SectionState
import dev.vladleesi.braindanceapp.ui.viewmodels.cards
import dev.vladleesi.braindanceapp.ui.viewmodels.showReleasingThisWeek
import dev.vladleesi.braindanceapp.ui.viewmodels.year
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
 * What Home shows. [heroCovers] are three covers for the hero's collage, picked at random from Popular and Most
 * anticipated once both have finished loading (see [heroCoverPicks]).
 */
@JsExport
class HomeView internal constructor(
    inputs: HomeInputs,
    context: ViewContext,
    coverSeed: Int,
) {
    val popular: Shelf<GameCard> = inputs.gameSections.popular.toShelf(GameCardModel::toCard)
    val anticipated: Shelf<GameCard> = inputs.gameSections.anticipated.toShelf(GameCardModel::toCard)
    val giveaways: Shelf<GiveawayCard> = inputs.otherSections.giveaways.toShelf(context::giveawayCard)
    val events: Shelf<EventCard> = inputs.otherSections.events.toShelf(EventCardModel::toCard)
    val releasingThisWeek: Shelf<GameCard> = inputs.gameSections.releasingThisWeek.toShelf(GameCardModel::toCard)

    /** False when no game releases this week, so the page leaves the section out: Kotlin decides, never the page. */
    val showReleasingThisWeek: Boolean = inputs.gameSections.releasingThisWeek.showReleasingThisWeek()

    /** True from [HomeScreen.refresh] until every section has finished. */
    val refreshing: Boolean = inputs.otherSections.refreshing
    val heroCovers: Array<ImageSources> =
        if (inputs.gameSections.popular is SectionState.Loading ||
            inputs.gameSections.anticipated is SectionState.Loading
        ) {
            emptyArray()
        } else {
            heroCoverPicks(popular.items, anticipated.items, coverSeed)
        }
}

private const val HERO_COVERS = 3

/**
 * Three covers from [popular] and [anticipated] together, each game once, in an order [seed] decides. The same seed
 * picks the same covers from the same games, so the collage holds still while other sections load, and a new seed
 * on the next visit picks others.
 */
internal fun heroCoverPicks(
    popular: Array<GameCard>,
    anticipated: Array<GameCard>,
    seed: Int,
): Array<ImageSources> =
    (popular + anticipated)
        .filter { it.image != null }
        .distinctBy { it.id }
        .shuffled(Random(seed))
        .take(HERO_COVERS)
        .mapNotNull { it.image }
        .toTypedArray()

/** Home's five sections, each loading and failing on its own. */
@JsExport
class HomeScreen internal constructor(
    homeRepo: HomeRepo,
    gamerPowerRepo: GamerPowerRepo,
    private val context: ViewContext,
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
            ) { gameSections, otherSections -> HomeInputs(gameSections, otherSections) },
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
        )

    private fun toView(inputs: HomeInputs): HomeView = HomeView(inputs, context, coverSeed)
}

/** The sections of games, which `combine` takes a few at a time. */
internal data class GameSections(
    val popular: SectionState<GameCardModel>,
    val releasingThisWeek: SectionState<GameCardModel>,
    val anticipated: SectionState<GameCardModel>,
)

internal data class OtherSections(
    val giveaways: SectionState<GiveawayItemModel>,
    val events: SectionState<EventCardModel>,
    val refreshing: Boolean,
)

internal data class HomeInputs(
    val gameSections: GameSections,
    val otherSections: OtherSections,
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
