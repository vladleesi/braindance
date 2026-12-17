// SPDX-License-Identifier: MPL-2.0

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.components.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardLabel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventDateLabel
import dev.vladleesi.braindanceapp.utils.eventTimeRange
import dev.vladleesi.braindanceapp.utils.toSafeExternalUrl
import kotlin.js.JsExport

// The view types several screens share. Every value is ready to show: text is formatted, links are checked, and
// closed sets are enums whose names the web app maps to its own strings and icons.

/** How a section or page that loads on its own stands. */
@JsExport
enum class LoadStatus {
    Loading,
    Ready,
    Empty,
    Failed,
}

/** Why a request failed, as the web app explains it. */
@JsExport
enum class ErrorKind {
    Network,
    Timeout,
    NotFound,
    RateLimited,
    Server,
    Unknown,
}

/** Whether more items follow the loaded ones in a list that loads page by page. */
@JsExport
enum class MoreKind {
    /** Every item is loaded. */
    None,

    /** More exist. They load when the list asks for them. */
    Available,

    Loading,

    /** The next page failed. It loads again only when the user retries. */
    Failed,
}

/**
 * One independently loaded section of cards, such as a Home row. [items] is empty unless [status] is ready, and
 * [error] is set only when it failed.
 */
@JsExport
class Shelf<T> internal constructor(
    val status: LoadStatus,
    val items: Array<T>,
    val error: ErrorKind?,
)

/** The IGDB image sizes the web app shows. TypeScript knows each one's width, which is display detail. */
@JsExport
enum class ImageSize {
    CoverSmall2x,
    CoverBig,
    CoverP720,
    ScreenshotMed,
    ScreenshotBig,
    ScreenshotP720,
    ScreenshotP1080,
    ScreenshotP1080Double,
}

/** The address of an image at one of IGDB's [size]s, derived here and passed the safe-link check. */
@JsExport
class ImageVariant internal constructor(
    val size: ImageSize,
    val url: String,
)

/**
 * An image as [src] and, where the image host serves several sizes, its addresses at each size, from the smallest.
 * Every address is HTTPS, or the configured API's own origin, and was checked and derived here. TypeScript only
 * formats them: it lists them as `srcset` width descriptors and never builds an address of its own.
 */
@JsExport
class ImageSources internal constructor(
    val src: String,
    val variants: Array<ImageVariant> = emptyArray(),
)

/** Why a game card stands out, shown under its title. */
@JsExport
enum class CardLabelKind {
    NewRelease,
    FullRelease,
    Showcased,

    /** The game came to a new platform; the label value names it when known. */
    NewPlatform,

    /** The year of its first release; the label value is the year. */
    ReleaseYear,

    /** It releases on the device's date. */
    ReleasesToday,

    /** It releases the day after. */
    ReleasesTomorrow,

    /** It releases later this week; the label value is the weekday as its upper-case English name, such as FRIDAY. */
    ReleasesOn,
}

/** A game as a card that opens its page at [path]. */
@JsExport
class GameCard internal constructor(
    model: GameCardModel,
) {
    val id: Int = model.id
    val title: String = model.title
    val path: String = AppPage.Game(model.id).toWebPath()
    val image: ImageSources? = coverSources(model.backgroundImageUrl)
    val labelKind: CardLabelKind? =
        when (model.label) {
            null -> null
            GameCardLabel.NewRelease -> CardLabelKind.NewRelease
            GameCardLabel.FullRelease -> CardLabelKind.FullRelease
            GameCardLabel.Showcased -> CardLabelKind.Showcased
            is GameCardLabel.NewPlatform -> CardLabelKind.NewPlatform
            is GameCardLabel.ReleaseYear -> CardLabelKind.ReleaseYear
            GameCardLabel.ReleasesToday -> CardLabelKind.ReleasesToday
            GameCardLabel.ReleasesTomorrow -> CardLabelKind.ReleasesTomorrow
            is GameCardLabel.ReleasesOn -> CardLabelKind.ReleasesOn
        }
    val labelValue: String? =
        when (val label = model.label) {
            is GameCardLabel.NewPlatform -> label.platform
            is GameCardLabel.ReleaseYear -> label.year.toString()
            is GameCardLabel.ReleasesOn -> label.weekday.name
            else -> null
        }
}

/** A platform family, which the web app shows as its logo or name. */
@JsExport
enum class PlatformKey {
    PlayStation,
    Xbox,
    PC,
    MacOS,
    Switch,
    IOS,
    Android,
    Linux,
    Other,
}

/** A giveaway as a card that opens its page at [path]. Empty values from the source are null. */
@JsExport
class GiveawayCard internal constructor(
    model: GiveawayItemModel,
    context: ViewContext,
) {
    val id: Int = model.id
    val title: String = model.title
    val path: String = AppPage.Giveaway(model.id).toWebPath()
    val image: ImageSources? = context.singleImage(model.image)

    /** The original price, such as "$4.99". */
    val worth: String? = model.worth.ifEmpty { null }

    /** How long it still runs, as the app writes it, such as "3 days" or "Ends soon". */
    val endLabel: String? = model.endDate.ifEmpty { null }
    val platforms: Array<PlatformKey> = model.platforms.map { it.toKey() }.toTypedArray()

    /** What is given away as the source names it, such as "Game" or "DLC". */
    val type: String? = model.type.ifEmpty { null }
}

/** Where an event is in time. */
@JsExport
enum class EventStatusKey {
    Live,
    Upcoming,
    Ended,
}

/** How an event card dates the event. */
@JsExport
enum class EventDateKind {
    /** Today, at the time in the date value. */
    Today,

    /** In the number of days in [EventCard.daysAway]. */
    InDays,

    /** On the date in the date value. */
    Absolute,
}

/** An event as a card that opens its page at [path]. Dates and times are formatted for the browser's locale. */
@JsExport
class EventCard internal constructor(
    model: EventCardModel,
) {
    val id: Int = model.id
    val name: String = model.name
    val path: String = AppPage.Events(model.id).toWebPath()
    val logo: ImageSources? =
        model.logoUrl
            .takeIf(String::isNotEmpty)
            ?.toSafeExternalUrl()
            ?.let { ImageSources(it) }
    val status: EventStatusKey = model.status.toKey()
    val dateKind: EventDateKind =
        when (model.cardDate) {
            is EventDateLabel.Today -> EventDateKind.Today
            is EventDateLabel.InDays -> EventDateKind.InDays
            is EventDateLabel.Absolute -> EventDateKind.Absolute
        }

    /** The time for [EventDateKind.Today] or the date for [EventDateKind.Absolute]; empty otherwise. */
    val dateValue: String =
        when (val date = model.cardDate) {
            is EventDateLabel.Today -> date.time
            is EventDateLabel.InDays -> ""
            is EventDateLabel.Absolute -> date.date
        }
    val daysAway: Int? = (model.cardDate as? EventDateLabel.InDays)?.days

    val startDate: String = model.startDate
    val endDate: String? = model.endDate

    /**
     * The day it starts, and the day it ends when that is another day. An [EventDateKind.Absolute] card shows the start
     * day alone, such as "Dec 1, 2026", where [dateValue] adds the time the apps show.
     */
    val startDay: String = model.startDay
    val endDay: String? = model.endDay

    /** The time it starts, and the time it ends when it ends the same day. */
    val startTime: String = model.startTime
    val endTime: String? = model.endTime

    /** The time it runs on its day, such as "4:00 – 8:00 AM", or its start time when it ends another day. */
    val timeRange: String = model.endTime?.let { eventTimeRange(model.startTime, it) } ?: model.startTime

    /** The stream, already checked as a safe external link. */
    val watchUrl: String? = model.watchUrl.toSafeExternalUrl()
}
