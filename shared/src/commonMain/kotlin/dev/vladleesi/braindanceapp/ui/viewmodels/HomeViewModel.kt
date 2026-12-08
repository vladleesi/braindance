// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.Outcome
import dev.vladleesi.braindanceapp.data.map
import dev.vladleesi.braindanceapp.data.models.games.GameItem
import dev.vladleesi.braindanceapp.data.models.games.GamingEvent
import dev.vladleesi.braindanceapp.data.models.games.TrendingGameItem
import dev.vladleesi.braindanceapp.data.models.giveaways.GiveawayResponse
import dev.vladleesi.braindanceapp.data.repository.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.repository.HomeRepo
import dev.vladleesi.braindanceapp.ui.components.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardLabel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.formatEndDate
import dev.vladleesi.braindanceapp.utils.giveawayPlatforms
import dev.vladleesi.braindanceapp.utils.toCoverUrl
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.time.Clock

class HomeViewModel(
    private val homeRepo: HomeRepo,
    private val gamerPowerRepo: GamerPowerRepo,
    clock: Clock = Clock.System,
) : ScreenViewModel() {
    private val _mostAnticipated = MutableStateFlow<SectionState<GameCardModel>>(SectionState.Loading)
    val mostAnticipated: StateFlow<SectionState<GameCardModel>> = _mostAnticipated.asStateFlow()

    private val _giveaways = MutableStateFlow<SectionState<GiveawayItemModel>>(SectionState.Loading)
    val giveaways: StateFlow<SectionState<GiveawayItemModel>> = _giveaways.asStateFlow()

    private val eventFeed = MutableStateFlow<SectionState<GamingEvent>>(SectionState.Loading)
    internal val events =
        eventCards(eventFeed, clock)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), SectionState.Loading)

    private val _trendingNow = MutableStateFlow<SectionState<GameCardModel>>(SectionState.Loading)
    val trendingNow: StateFlow<SectionState<GameCardModel>> = _trendingNow.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)

    /** True from a pull-to-refresh until all sections have finished reloading. */
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    // One running load per section: starting a section again cancels its previous load, so an older response can never
    // replace a newer one.
    private var trendingJob: Job? = null
    private var mostAnticipatedJob: Job? = null
    private var giveawaysJob: Job? = null
    private var eventsJob: Job? = null
    private var refreshJob: Job? = null

    // Sections whose load was still running when the app went to the background, and whether the app is in front now.
    // A load that spans a stop can fail only because the connection died while the app was frozen, so when it fails
    // after the app is back, it is asked for once more.
    private val loadsAcrossStop = mutableSetOf<HomeSection>()
    private var inFront = true

    override fun onLoad() {
        loadTrendingNow()
        loadMostAnticipated()
        loadGiveaways()
        loadEvents()
    }

    override fun onRefresh() {
        refreshJob?.cancel()
        _isRefreshing.value = true
        onLoad()
        val sections = listOfNotNull(trendingJob, mostAnticipatedJob, giveawaysJob, eventsJob)
        refreshJob =
            viewModelScope.launch {
                sections.joinAll()
                _isRefreshing.value = false
            }
    }

    /** The app left the screen: whatever is loading now is remembered, see [loadsAcrossStop]. */
    fun appStopped() {
        inFront = false
        sectionStates.forEach { (section, state) ->
            if (state.value is SectionState.Loading) loadsAcrossStop += section
        }
    }

    /** The app is back: loads again what failed meanwhile ([reloadFailedSections]). */
    fun appResumed() {
        inFront = true
        reloadFailedSections()
    }

    /**
     * Loads again every section that ended in an error, once, when the app comes back to the screen. A section that is
     * loading or has its cards is left as it is, and one that is already loading again from an earlier return is not
     * started a second time, so rapid returns keep one load per section.
     */
    fun reloadFailedSections() {
        sectionStates.forEach { (section, state) -> if (state.value is SectionState.Error) reload(section) }
    }

    private fun reload(section: HomeSection) =
        when (section) {
            HomeSection.Trending -> loadTrendingNow()
            HomeSection.Anticipated -> loadMostAnticipated()
            HomeSection.Giveaways -> loadGiveaways()
            HomeSection.Events -> loadEvents()
        }

    private val sectionStates: Map<HomeSection, StateFlow<SectionState<*>>>
        get() =
            mapOf(
                HomeSection.Trending to _trendingNow,
                HomeSection.Anticipated to _mostAnticipated,
                HomeSection.Giveaways to _giveaways,
                HomeSection.Events to eventFeed,
            )

    fun loadMostAnticipated(pageSize: Int = HomeRepo.ANTICIPATED_PAGE_SIZE) {
        mostAnticipatedJob =
            loadSection(HomeSection.Anticipated, mostAnticipatedJob, _mostAnticipated) {
                homeRepo.mostAnticipated(pageSize = pageSize).map { it.toGameCardModels() }
            }
    }

    fun loadGiveaways(pageSize: Int = PAGE_SIZE) {
        giveawaysJob =
            loadSection(HomeSection.Giveaways, giveawaysJob, _giveaways) {
                gamerPowerRepo.giveaways(pageSize = pageSize).map { it.mapperGiveawayModel() }
            }
    }

    fun loadEvents() {
        eventsJob =
            loadSection(HomeSection.Events, eventsJob, eventFeed) {
                homeRepo.events().map { events ->
                    events.distinctBy { it.id }
                }
            }
    }

    fun loadTrendingNow() {
        trendingJob =
            loadSection(HomeSection.Trending, trendingJob, _trendingNow) {
                homeRepo.trendingNow().map { items -> items.map { it.toGameCardModel() }.distinctBy { it.id } }
            }
    }

    private fun <T> loadSection(
        section: HomeSection,
        previous: Job?,
        state: MutableStateFlow<SectionState<T>>,
        load: suspend () -> Outcome<List<T>>,
    ): Job {
        previous?.cancel()
        return viewModelScope.launch {
            state.value = SectionState.Loading
            // A mark from an older load does not belong to this one.
            loadsAcrossStop.remove(section)
            val outcome = load()
            val spannedStop = loadsAcrossStop.remove(section)
            state.value =
                when (outcome) {
                    is Outcome.Success -> SectionState.Success(outcome.value)
                    is Outcome.Failure -> SectionState.Error(outcome.error)
                }
            // Failed after the app came back from a stop: ask once more. The flag was cleared above, so a second
            // failure stays an error, and the section's job is replaced, never doubled.
            if (spannedStop && inFront && state.value is SectionState.Error) reload(section)
        }
    }

    // Lazy lists need unique keys.
    private fun List<GiveawayResponse>.mapperGiveawayModel() =
        mapNotNull { it.toGiveawayItemModel() }.distinctBy { it.id }

    private companion object {
        private const val PAGE_SIZE = 20
    }

    private fun List<GameItem>.toGameCardModels() = mapNotNull { it.toGameCardModel() }.distinctBy { it.id }
}

private enum class HomeSection { Trending, Anticipated, Giveaways, Events }

/** Maps a game to its card with an optional [label], or null without an ID, since such a card cannot be opened. */
internal fun GameItem.toGameCardModel(label: GameCardLabel? = null): GameCardModel? {
    val id = id ?: return null
    return GameCardModel(
        id = id,
        title = name.orEmpty(),
        backgroundImageUrl = cover?.url?.toCoverUrl(CoverSize.P_720).orEmpty(),
        label = label,
    )
}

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

/** Maps a trending card; a reason this client does not know is omitted rather than shown generically. */
internal fun TrendingGameItem.toGameCardModel() =
    GameCardModel(
        id = id,
        title = name.orEmpty(),
        backgroundImageUrl = cover?.url?.toCoverUrl(CoverSize.P_720).orEmpty(),
        label =
            when (reason) {
                "new_release" -> GameCardLabel.NewRelease
                "full_release" -> GameCardLabel.FullRelease
                "showcased" -> GameCardLabel.Showcased
                "new_platform" -> GameCardLabel.NewPlatform(platform?.takeIf(String::isNotBlank))
                else -> null
            },
    )
