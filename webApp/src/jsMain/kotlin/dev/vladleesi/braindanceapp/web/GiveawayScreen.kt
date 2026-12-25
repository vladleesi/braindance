// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRepo
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayDetails
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayDetailsState
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayDetailsViewModel
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayEnding
import dev.vladleesi.braindanceapp.utils.formatShortDate
import dev.vladleesi.braindanceapp.utils.toSafeExternalUrl
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlin.js.JsExport

/** When a giveaway ends, decided on the day it was loaded. */
@JsExport
enum class GiveawayEndingKind {
    /** The source gives no end date. */
    OpenEnded,

    /** It ends on [GiveawayPage.endDate], [GiveawayPage.daysLeft] days from today: 0 is today. */
    EndsOn,

    /** It is over; [GiveawayPage.endDate] is set when the source dated it. */
    Ended,
}

/**
 * A giveaway's page. Dates are written as "Dec 31, 2026". [openUrl] and [sourceUrl] passed the safe-link check and
 * are null when the giveaway has none. Empty text from the source is null.
 */
@JsExport
class GiveawayPage internal constructor(
    id: Int,
    details: GiveawayDetails,
    origins: WebOrigins,
) {
    val title: String = details.title
    val image: ImageSources? = origins.singleImage(details.imageUrl)
    val worth: String? = details.worth.ifEmpty { null }
    val type: String? = details.type.ifEmpty { null }
    val claimedCount: Int = details.claimedCount
    val claimedText: String = details.claimedCount.withThousandsSeparators()
    val platforms: Array<PlatformKey> = details.platforms.map { it.toKey() }.toTypedArray()
    val platformNames: Array<String> = details.platformNames.toTypedArray()
    val description: String? = details.description.ifEmpty { null }

    /** The claim steps without their numbers; a single step is plain text. */
    val claimSteps: Array<String> = details.claimSteps.toTypedArray()
    val ending: GiveawayEndingKind =
        when (details.ending) {
            GiveawayEnding.OpenEnded -> GiveawayEndingKind.OpenEnded
            is GiveawayEnding.EndsOn -> GiveawayEndingKind.EndsOn
            is GiveawayEnding.Ended -> GiveawayEndingKind.Ended
        }
    val endDate: String? =
        when (val ending = details.ending) {
            GiveawayEnding.OpenEnded -> null
            is GiveawayEnding.EndsOn -> ending.date.formatShortDate()
            is GiveawayEnding.Ended -> ending.date?.formatShortDate()
        }
    val daysLeft: Int? = (details.ending as? GiveawayEnding.EndsOn)?.daysLeft
    val addedOn: String? = details.addedOn?.formatShortDate()
    val openUrl: String? = details.openUrl.toSafeExternalUrl()
    val sourceUrl: String? = details.sourceUrl.toSafeExternalUrl()
    val shareUrl: String? = origins.shareUrl(AppPage.Giveaway(id))
}

@JsExport
class GiveawayView internal constructor(
    val phase: DetailPhase,
    val error: ErrorKind?,
    val giveaway: GiveawayPage?,
    val title: String?,
)

/** A giveaway's page. One opened from a loaded list shows at once, without a request. */
@JsExport
class GiveawayScreen internal constructor(
    private val id: Int,
    repo: GamerPowerRepo,
    private val origins: WebOrigins,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("giveaway") { GiveawayDetailsViewModel(id, repo) }
    private val view = DerivedView(viewModel.giveawayDetailsState.value, ::toView)

    val state: Observable<GiveawayView> = view.observable

    init {
        viewModel.load()
        view.follow(viewModel.viewModelScope, viewModel.giveawayDetailsState)
    }

    /** Loads the page again after it failed. */
    fun retry() {
        if (!scope.disposed && viewModel.giveawayDetailsState.value is GiveawayDetailsState.Error) viewModel.refresh()
    }

    fun dispose() = scope.dispose()

    private fun toView(state: GiveawayDetailsState): GiveawayView {
        val page = (state as? GiveawayDetailsState.Success)?.giveawayDetails?.let { page(it) }
        return GiveawayView(
            phase =
                when (state) {
                    GiveawayDetailsState.Loading -> DetailPhase.Loading
                    is GiveawayDetailsState.Success -> DetailPhase.Ready
                    GiveawayDetailsState.NotFound -> DetailPhase.NotFound
                    is GiveawayDetailsState.Error -> DetailPhase.Failed
                },
            error = (state as? GiveawayDetailsState.Error)?.error?.toKind(),
            giveaway = page,
            title = page?.title?.takeIf(String::isNotBlank),
        )
    }

    private fun page(details: GiveawayDetails): GiveawayPage = GiveawayPage(id, details, origins)
}
