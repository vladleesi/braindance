// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.repository.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.repository.HomeRepo
import dev.vladleesi.braindanceapp.ui.components.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.HomeViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.SectionState
import kotlinx.coroutines.flow.combine
import kotlin.js.JsExport
import kotlin.random.Random

/** A section of Home, and of Discover for the two game rows. */
@JsExport
enum class HomeSection {
    Popular,
    Anticipated,
    Giveaways,
    Events,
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
    val popular: Shelf<GameCard> = inputs.popular.toShelf(GameCardModel::toCard)
    val anticipated: Shelf<GameCard> = inputs.anticipated.toShelf(GameCardModel::toCard)
    val giveaways: Shelf<GiveawayCard> = inputs.giveaways.toShelf(context::giveawayCard)
    val events: Shelf<EventCard> = inputs.events.toShelf(EventCardModel::toCard)

    /** True from [HomeScreen.refresh] until every section has finished. */
    val refreshing: Boolean = inputs.refreshing
    val heroCovers: Array<ImageSources> =
        if (inputs.popular is SectionState.Loading || inputs.anticipated is SectionState.Loading) {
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

/** Home's four sections, each loading and failing on its own. */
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
                viewModel.trendingNow,
                viewModel.mostAnticipated,
                viewModel.giveaways,
                viewModel.events,
                viewModel.isRefreshing,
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
            viewModel.trendingNow.value,
            viewModel.mostAnticipated.value,
            viewModel.giveaways.value,
            viewModel.events.value,
            viewModel.isRefreshing.value,
        )

    private fun toView(inputs: HomeInputs): HomeView = HomeView(inputs, context, coverSeed)
}

internal data class HomeInputs(
    val popular: SectionState<GameCardModel>,
    val anticipated: SectionState<GameCardModel>,
    val giveaways: SectionState<GiveawayItemModel>,
    val events: SectionState<EventCardModel>,
    val refreshing: Boolean,
)

internal val SectionState<*>.failed: Boolean get() = this is SectionState.Error

/** What Discover shows besides search: the Popular and Most anticipated rows. */
@JsExport
class DiscoverView internal constructor(
    val popular: Shelf<GameCard>,
    val anticipated: Shelf<GameCard>,
)

/** Discover's two rows of games, loaded from the same calls as Home's. */
@JsExport
class DiscoverScreen internal constructor(
    homeRepo: HomeRepo,
    gamerPowerRepo: GamerPowerRepo,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("discover") { HomeViewModel(homeRepo, gamerPowerRepo) }
    private val view =
        DerivedView(viewModel.trendingNow.value to viewModel.mostAnticipated.value) { (popular, anticipated) ->
            DiscoverView(popular.toShelf(GameCardModel::toCard), anticipated.toShelf(GameCardModel::toCard))
        }

    val state: Observable<DiscoverView> = view.observable

    init {
        viewModel.loadTrendingNow()
        viewModel.loadMostAnticipated()
        view.follow(viewModel.viewModelScope, combine(viewModel.trendingNow, viewModel.mostAnticipated, ::Pair))
    }

    /** Loads [section] again after it failed; Discover has only the two game rows, so other sections do nothing. */
    fun retry(section: HomeSection) {
        if (scope.disposed) return
        when (section) {
            HomeSection.Popular -> if (viewModel.trendingNow.value.failed) viewModel.loadTrendingNow()
            HomeSection.Anticipated -> if (viewModel.mostAnticipated.value.failed) viewModel.loadMostAnticipated()
            HomeSection.Giveaways, HomeSection.Events -> Unit
        }
    }

    fun dispose() = scope.dispose()
}
