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
import dev.vladleesi.braindanceapp.utils.utcDateOrNull
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * Home's sections, each loading and failing on its own, and the counts the web's hero shows. [clock] and [zone]
 * decide which release days are this week: the device's date, read again at every midnight.
 */
class HomeViewModel(
    private val homeRepo: HomeRepo,
    private val gamerPowerRepo: GamerPowerRepo,
    private val clock: Clock = Clock.System,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : SectionsViewModel<HomeSection>() {
    private val _mostAnticipated = MutableStateFlow<SectionState<GameCardModel>>(SectionState.Loading)
    val mostAnticipated: StateFlow<SectionState<GameCardModel>> = _mostAnticipated.asStateFlow()

    private val _giveaways = MutableStateFlow<SectionState<GiveawayItemModel>>(SectionState.Loading)
    val giveaways: StateFlow<SectionState<GiveawayItemModel>> = _giveaways.asStateFlow()

    private val eventFeed = MutableStateFlow<SectionState<GamingEvent>>(SectionState.Loading)
    val events =
        eventCards(eventFeed, clock)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), SectionState.Loading)

    private val _trendingNow = MutableStateFlow<SectionState<GameCardModel>>(SectionState.Loading)
    val trendingNow: StateFlow<SectionState<GameCardModel>> = _trendingNow.asStateFlow()

    private val weekFeed = MutableStateFlow<SectionState<GameItem>>(SectionState.Loading)

    /**
     * Releasing this week: at most [WEEK_CARD_COUNT] games whose first release is on today's date or the six days
     * after it, earliest day first. Empty means there is nothing to show, see [showReleasingThisWeek].
     */
    val releasingThisWeek =
        releaseCards(weekFeed, clock, zone)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), SectionState.Loading)

    private val _giveawayTotal = MutableStateFlow<Int?>(null)

    /** How many giveaways the last successful load listed, beyond the first page the shelf shows. Null before one. */
    val giveawayTotal: StateFlow<Int?> = _giveawayTotal.asStateFlow()

    /**
     * How many games come out from today through the next six days, every one of them and not only the ones the shelf
     * shows. Null while the week loads or after it failed.
     */
    val releaseTotal: StateFlow<Int?> =
        combine(weekFeed, localDates(clock, zone)) { state, today ->
            (state as? SectionState.Success)?.items?.let { releasesInWeek(it, today).size }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private val _isRefreshing = MutableStateFlow(false)

    /** True from a pull-to-refresh until all sections have finished reloading. */
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    // One running load per section: starting a section again cancels its previous load, so an older response can never
    // replace a newer one.
    private var trendingJob: Job? = null
    private var mostAnticipatedJob: Job? = null
    private var giveawaysJob: Job? = null
    private var eventsJob: Job? = null
    private var weekJob: Job? = null
    private var refreshJob: Job? = null

    // The device's date when the week's games were last loaded, to load them again when the app returns on a later day.
    private var weekLoadedOn: LocalDate? = null

    override fun onLoad() {
        loadTrendingNow()
        loadReleasingThisWeek()
        loadMostAnticipated()
        loadGiveaways()
        loadEvents()
    }

    override fun onRefresh() {
        refreshJob?.cancel()
        _isRefreshing.value = true
        onLoad()
        val jobs =
            listOfNotNull(
                trendingJob,
                weekJob,
                mostAnticipatedJob,
                giveawaysJob,
                eventsJob,
            )
        refreshJob =
            viewModelScope.launch {
                jobs.joinAll()
                _isRefreshing.value = false
            }
    }

    /**
     * The app is back: loads again what failed meanwhile ([reloadFailedSections]), and the week's games when the
     * device's date is later than when they were loaded.
     */
    override fun appResumed() {
        super.appResumed()
        reloadStaleWeek()
    }

    /**
     * Loads the week's games again, keeping the cards on screen, when the device's date is later than when they were
     * loaded. A failed load changes nothing: the next return asks again. A load that is running is not doubled.
     */
    private fun reloadStaleWeek() {
        val loadedOn = weekLoadedOn ?: return
        val today = localToday()
        if (weekFeed.value !is SectionState.Success || today <= loadedOn || weekJob?.isActive == true) return
        weekJob =
            viewModelScope.launch {
                val outcome = homeRepo.releasingThisWeek()
                if (outcome is Outcome.Success) {
                    weekFeed.value = SectionState.Success(outcome.value)
                    weekLoadedOn = today
                }
            }
    }

    private fun localToday(): LocalDate = clock.now().toLocalDateTime(zone()).date

    override fun reload(section: HomeSection) =
        when (section) {
            HomeSection.Trending -> loadTrendingNow()
            HomeSection.Anticipated -> loadMostAnticipated()
            HomeSection.Giveaways -> loadGiveaways()
            HomeSection.Events -> loadEvents()
            HomeSection.ReleasingThisWeek -> loadReleasingThisWeek()
        }

    override val sectionStates: Map<HomeSection, StateFlow<SectionState<*>>>
        get() =
            mapOf(
                HomeSection.Trending to _trendingNow,
                HomeSection.Anticipated to _mostAnticipated,
                HomeSection.Giveaways to _giveaways,
                HomeSection.Events to eventFeed,
                HomeSection.ReleasingThisWeek to weekFeed,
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
                // The whole list is one response, so its size is the total and the shelf takes its first page.
                val outcome = gamerPowerRepo.allGiveaways()
                if (outcome is Outcome.Success) _giveawayTotal.value = outcome.value.size
                outcome.map { it.take(pageSize).mapperGiveawayModel() }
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

    fun loadReleasingThisWeek() {
        weekJob =
            loadSection(HomeSection.ReleasingThisWeek, weekJob, weekFeed) {
                val today = localToday()
                homeRepo.releasingThisWeek().also { if (it is Outcome.Success) weekLoadedOn = today }
            }
    }

    fun loadTrendingNow() {
        trendingJob =
            loadSection(HomeSection.Trending, trendingJob, _trendingNow) {
                homeRepo.trendingNow().map { items -> items.map { it.toGameCardModel() }.distinctBy { it.id } }
            }
    }

    // Lazy lists need unique keys.
    private fun List<GiveawayResponse>.mapperGiveawayModel() =
        mapNotNull { it.toGiveawayItemModel() }.distinctBy { it.id }

    private companion object {
        private const val PAGE_SIZE = 20
    }
}

enum class HomeSection { Trending, Anticipated, Giveaways, Events, ReleasingThisWeek }

// Lazy lists need unique keys.
internal fun List<GameItem>.toGameCardModels() = mapNotNull { it.toGameCardModel() }.distinctBy { it.id }

/**
 * Whether Home shows Releasing this week: while it loads, when it failed so it can be retried, and when games release
 * this week. A week without games hides it.
 */
fun SectionState<GameCardModel>.showReleasingThisWeek(): Boolean = this !is SectionState.Success || items.isNotEmpty()

/** How many games Releasing this week shows. */
internal const val WEEK_CARD_COUNT = 10

/** The days from today the week covers, besides today. */
private const val WEEK_LAST_DAY_OFFSET = 6

/** The device's date, again whenever it changes. */
private fun localDates(
    clock: Clock,
    zone: () -> TimeZone,
): Flow<LocalDate> = eventTicks(clock).map { it.toLocalDateTime(zone()).date }.distinctUntilChanged()

internal fun releaseCards(
    feed: Flow<SectionState<GameItem>>,
    clock: Clock,
    zone: () -> TimeZone,
): Flow<SectionState<GameCardModel>> =
    combine(feed, localDates(clock, zone)) { state, today ->
        when (state) {
            is SectionState.Success -> SectionState.Success(releasesThisWeek(state.items, today))
            is SectionState.Error -> state
            SectionState.Loading -> SectionState.Loading
        }
    }

/**
 * The first [WEEK_CARD_COUNT] of [games], in the order the API ranks them, whose first release is [today] or one of
 * the six days after it, then sorted by day.
 */
internal fun releasesThisWeek(
    games: List<GameItem>,
    today: LocalDate,
): List<GameCardModel> =
    releasesInWeek(games, today)
        .take(WEEK_CARD_COUNT)
        .sortedBy { (releaseDay, _) -> releaseDay }
        .map { (_, card) -> card }

/**
 * Every game of [games] whose first release is [today] or one of the six days after it, once each, with its release
 * day, in the order the API ranks them. A release day is the UTC date of the game's timestamp, because the API stores
 * a day as midnight UTC. [today] is the device's date, so a game is never counted a day early or late for it.
 */
internal fun releasesInWeek(
    games: List<GameItem>,
    today: LocalDate,
): List<Pair<LocalDate, GameCardModel>> {
    val lastDay = today.plus(WEEK_LAST_DAY_OFFSET, DateTimeUnit.DAY)
    return games
        .mapNotNull { game ->
            val releaseDay =
                game.firstReleaseDate?.utcDateOrNull()?.takeIf { it in today..lastDay } ?: return@mapNotNull null
            val label =
                when (today.daysUntil(releaseDay)) {
                    0 -> GameCardLabel.ReleasesToday
                    1 -> GameCardLabel.ReleasesTomorrow
                    else -> GameCardLabel.ReleasesOn(releaseDay.dayOfWeek)
                }
            game.toGameCardModel(label)?.let { card -> releaseDay to card }
        }.distinctBy { (_, card) -> card.id }
}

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
