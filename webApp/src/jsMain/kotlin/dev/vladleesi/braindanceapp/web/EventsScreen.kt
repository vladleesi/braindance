// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.repository.HomeRepo
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventDetail
import dev.vladleesi.braindanceapp.ui.viewmodels.EventStatus
import dev.vladleesi.braindanceapp.ui.viewmodels.EventsViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.SectionState
import kotlin.js.JsExport

/**
 * The events list in the API's order, split into the events that are live or still to come and those that ended. A
 * card's status follows the clock, so an event moves between the two while the page is open. [shareUrl] is the list's
 * public link, or null when the build has no public origin.
 */
@JsExport
class EventsView internal constructor(
    val phase: LoadStatus,
    val liveAndUpcoming: Array<EventCard>,
    val past: Array<EventCard>,
    val error: ErrorKind?,
    val shareUrl: String?,
)

@JsExport
class EventsScreen internal constructor(
    repo: HomeRepo,
    private val context: ViewContext,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("events") { EventsViewModel(id = null, homeRepo = repo) }
    private val view = DerivedView(viewModel.events.value, ::toView)

    val state: Observable<EventsView> = view.observable

    init {
        viewModel.load()
        view.follow(viewModel.viewModelScope, viewModel.events)
    }

    /** Loads the list again after it failed. */
    fun retry() {
        if (!scope.disposed && viewModel.events.value.failed) viewModel.refresh()
    }

    fun dispose() = scope.dispose()

    private fun toView(state: SectionState<EventCardModel>): EventsView {
        val events = (state as? SectionState.Success)?.items.orEmpty()
        val (ended, current) = events.partition { it.status == EventStatus.ENDED }
        return EventsView(
            phase =
                when {
                    state is SectionState.Loading -> LoadStatus.Loading
                    state is SectionState.Error -> LoadStatus.Failed
                    events.isEmpty() -> LoadStatus.Empty
                    else -> LoadStatus.Ready
                },
            liveAndUpcoming = current.map(EventCardModel::toCard).toTypedArray(),
            past = ended.map(EventCardModel::toCard).toTypedArray(),
            error = (state as? SectionState.Error)?.error?.toKind(),
            shareUrl = context.shareUrl(AppPage.Events()),
        )
    }
}

/** How an event's page stands. */
@JsExport
enum class EventPhase {
    Loading,
    Ready,

    /** Neither the event nor any game for it is known. */
    Unavailable,

    /** Loading failed; [EventView.event] may still be known from the list. */
    Failed,
}

/** An event's page: the event when the list has it, and the games it showed. */
@JsExport
class EventView internal constructor(
    id: Int,
    detail: EventDetail,
    context: ViewContext,
) {
    val phase: EventPhase =
        when (detail) {
            EventDetail.Loading -> EventPhase.Loading
            is EventDetail.Ready -> EventPhase.Ready
            EventDetail.Unavailable -> EventPhase.Unavailable
            is EventDetail.Error -> EventPhase.Failed
        }
    val error: ErrorKind? = (detail as? EventDetail.Error)?.error?.toKind()
    val event: EventCard? = detail.knownEvent()?.toCard()
    val games: Array<GameCard> =
        (detail as? EventDetail.Ready)
            ?.games
            .orEmpty()
            .map(GameCardModel::toCard)
            .toTypedArray()
    val title: String? = event?.name?.takeIf(String::isNotBlank)
    val shareUrl: String? = context.shareUrl(AppPage.Events(id))
}

@JsExport
class EventScreen internal constructor(
    private val id: Int,
    repo: HomeRepo,
    private val context: ViewContext,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("event") { EventsViewModel(id = id, homeRepo = repo) }
    private val view = DerivedView(viewModel.detail.value, ::toView)

    val state: Observable<EventView> = view.observable

    init {
        viewModel.load()
        view.follow(viewModel.viewModelScope, viewModel.detail)
    }

    /** Loads the page again after it failed. */
    fun retry() {
        if (!scope.disposed && viewModel.detail.value is EventDetail.Error) viewModel.refresh()
    }

    fun dispose() = scope.dispose()

    private fun toView(detail: EventDetail): EventView = EventView(id, detail, context)
}

/** The event when the list has it, which a failed page may still show. */
private fun EventDetail.knownEvent(): EventCardModel? =
    when (this) {
        is EventDetail.Ready -> event
        is EventDetail.Error -> event
        else -> null
    }
