// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.discover

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.data.map
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.common.SectionsViewModel
import dev.vladleesi.braindanceapp.ui.common.toGameCardModels
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * What Discover shows while nothing is searched: Top games of the year and Popular of all time. They load only when
 * Discover opens, each on its own, with the loading, retry and return rules of Home's shelves.
 */
class DiscoverViewModel(
    private val homeRepo: HomeRepo,
) : SectionsViewModel<DiscoverSection>() {
    private val _topOfYear = MutableStateFlow<SectionState<TopGames>>(SectionState.Loading)

    /** Top games of the year: one [TopGames] once loaded, so the games and their year arrive together. */
    val topOfYear: StateFlow<SectionState<TopGames>> = _topOfYear.asStateFlow()

    private val _allTime = MutableStateFlow<SectionState<GameCardModel>>(SectionState.Loading)
    val allTime: StateFlow<SectionState<GameCardModel>> = _allTime.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)

    /** True from [refresh] until both sections have finished loading. */
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private var topOfYearJob: Job? = null
    private var allTimeJob: Job? = null
    private var refreshJob: Job? = null

    override val sectionStates: Map<DiscoverSection, StateFlow<SectionState<*>>>
        get() = mapOf(DiscoverSection.TopOfYear to _topOfYear, DiscoverSection.AllTime to _allTime)

    override fun onLoad() {
        loadTopOfYear()
        loadAllTime()
    }

    override fun onRefresh() {
        refreshJob?.cancel()
        _isRefreshing.value = true
        onLoad()
        val jobs = listOfNotNull(topOfYearJob, allTimeJob)
        refreshJob =
            viewModelScope.launch {
                jobs.joinAll()
                _isRefreshing.value = false
            }
    }

    override fun reload(section: DiscoverSection) =
        when (section) {
            DiscoverSection.TopOfYear -> loadTopOfYear()
            DiscoverSection.AllTime -> loadAllTime()
        }

    fun loadTopOfYear() {
        topOfYearJob =
            loadSection(DiscoverSection.TopOfYear, topOfYearJob, _topOfYear) {
                homeRepo.topOfYear().map { response ->
                    listOf(TopGames(response.year, response.games.toGameCardModels().take(TOP_GAMES_COUNT)))
                }
            }
    }

    fun loadAllTime() {
        allTimeJob =
            loadSection(DiscoverSection.AllTime, allTimeJob, _allTime) {
                homeRepo.allTime().map { it.toGameCardModels() }
            }
    }
}

enum class DiscoverSection { TopOfYear, AllTime }

/** The games Top games of the year ranks, best first, and the [year] they were released in. */
data class TopGames(
    val year: Int,
    val games: List<GameCardModel>,
)

/** The ranked games of [this] once loaded, otherwise its loading or failed state unchanged. */
fun SectionState<TopGames>.cards(): SectionState<GameCardModel> =
    when (this) {
        is SectionState.Success -> SectionState.Success(items.flatMap(TopGames::games))
        is SectionState.Error -> this
        SectionState.Loading -> SectionState.Loading
    }

/** The year of the loaded games, or null while loading or after a failure, when the shelf has no year to name. */
fun SectionState<TopGames>.year(): Int? = (this as? SectionState.Success)?.items?.firstOrNull()?.year

private const val TOP_GAMES_COUNT = 10
