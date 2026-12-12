// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.shareUrl
import dev.vladleesi.braindanceapp.ui.components.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventStatus
import dev.vladleesi.braindanceapp.ui.viewmodels.MoreResults
import dev.vladleesi.braindanceapp.ui.viewmodels.SectionState
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.ParentPlatformType
import dev.vladleesi.braindanceapp.utils.largeCoverUrlAtOrNull
import dev.vladleesi.braindanceapp.utils.toSafeExternalUrl
import io.ktor.http.URLProtocol
import io.ktor.http.Url

/**
 * What the views are built against: the configured API's origin, whose own image addresses are allowed beside HTTPS
 * ones (an API run locally serves plain HTTP), the web app's public origin for share links, and the origin of the page
 * that runs, which YouTube's player answers to.
 */
internal class ViewContext(
    apiBaseUrl: String,
    val webOrigin: String,
    val pageOrigin: String,
) {
    private val apiOrigin: String? = originOf(apiBaseUrl)

    /** [url] when it is safe to load as an image: HTTPS without credentials, or on the configured API's origin. */
    fun imageUrl(url: String?): String? {
        val candidate = url?.trim()?.takeIf(String::isNotEmpty) ?: return null
        candidate.toSafeExternalUrl()?.let { return FixtureImages.dataUrlOrNull(it) ?: it }
        return candidate.takeIf { apiOrigin != null && originOf(it) == apiOrigin }
    }

    /** The canonical link to [page] on the web app, or null when it would not open the same page again. */
    fun shareUrl(page: AppPage): String? = page.shareUrl(webOrigin)
}

private fun originOf(url: String): String? =
    runCatching { Url(url) }
        .getOrNull()
        ?.takeIf { it.host.isNotEmpty() && it.user == null && it.protocol in WebProtocols }
        ?.let { "${it.protocol.name}://${it.host}:${it.port}" }

private val WebProtocols = setOf(URLProtocol.HTTP, URLProtocol.HTTPS)

internal fun DataError.toKind(): ErrorKind =
    when (this) {
        DataError.Network -> ErrorKind.Network
        DataError.Timeout -> ErrorKind.Timeout
        DataError.NotFound -> ErrorKind.NotFound
        DataError.RateLimited -> ErrorKind.RateLimited
        DataError.Server -> ErrorKind.Server
        DataError.Unknown -> ErrorKind.Unknown
    }

internal fun MoreResults.toKind(): MoreKind =
    when (this) {
        MoreResults.Available -> MoreKind.Available
        MoreResults.Loading -> MoreKind.Loading
        is MoreResults.Failed -> MoreKind.Failed
        MoreResults.None -> MoreKind.None
    }

internal fun MoreResults.errorKind(): ErrorKind? = (this as? MoreResults.Failed)?.error?.toKind()

/** A section as a shelf: its cards once loaded, and why it failed otherwise. */
internal inline fun <M, reified T> SectionState<M>.toShelf(toCard: (M) -> T): Shelf<T> =
    when (this) {
        SectionState.Loading -> Shelf(LoadStatus.Loading, emptyArray(), null)
        is SectionState.Error -> Shelf(LoadStatus.Failed, emptyArray(), error.toKind())
        is SectionState.Success ->
            if (items.isEmpty()) {
                Shelf(LoadStatus.Empty, emptyArray(), null)
            } else {
                Shelf(LoadStatus.Ready, items.map(toCard).toTypedArray(), null)
            }
    }

// IGDB's cover sizes below the 720p one cards request, with their widths: about 13 KB and 21 KB as WebP.
private const val COVER_SMALL_2X_WIDTH = 180
private const val COVER_BIG_WIDTH = 264
private const val P_720_COVER_WIDTH = 540
private val coverLadder =
    listOf(
        CoverSize.COVER_SMALL_2X to COVER_SMALL_2X_WIDTH,
        CoverSize.COVER_BIG to COVER_BIG_WIDTH,
    )

/**
 * An IGDB cover at the 720p size the app requests, with IGDB's smaller sizes for narrow cards. The compact list stops
 * at the 264 px size, so a phone's cover density can fall to about 2x instead of loading the 540 px size.
 */
internal fun coverSources(url: String?): ImageSources? {
    val src = url?.takeIf(String::isNotEmpty)?.toSafeExternalUrl() ?: return null
    FixtureImages.dataUrlOrNull(src)?.let { return ImageSources(it, null) }
    val smaller =
        coverLadder
            .mapNotNull { (size, width) -> src.largeCoverUrlAtOrNull(size)?.let { "$it ${width}w" } }
            .takeIf { it.size == coverLadder.size }
    val srcSet = smaller?.plus("$src ${P_720_COVER_WIDTH}w")?.joinToString(", ")
    return ImageSources(src, srcSet, smaller?.joinToString(", "))
}

/** An image with one size, such as a giveaway's from the API. */
internal fun ViewContext.singleImage(url: String?): ImageSources? = imageUrl(url)?.let { ImageSources(it, null) }

internal fun GameCardModel.toCard(): GameCard = GameCard(this)

internal fun ParentPlatformType.toKey(): PlatformKey =
    when (this) {
        ParentPlatformType.PlayStation -> PlatformKey.PlayStation
        ParentPlatformType.Xbox -> PlatformKey.Xbox
        ParentPlatformType.PC -> PlatformKey.PC
        ParentPlatformType.MacOS -> PlatformKey.MacOS
        ParentPlatformType.Switch -> PlatformKey.Switch
        ParentPlatformType.IOS -> PlatformKey.IOS
        ParentPlatformType.Android -> PlatformKey.Android
        ParentPlatformType.Linux -> PlatformKey.Linux
        ParentPlatformType.Other -> PlatformKey.Other
    }

internal fun ViewContext.giveawayCard(model: GiveawayItemModel): GiveawayCard = GiveawayCard(model, this)

internal fun EventStatus.toKey(): EventStatusKey =
    when (this) {
        EventStatus.LIVE -> EventStatusKey.Live
        EventStatus.UPCOMING -> EventStatusKey.Upcoming
        EventStatus.ENDED -> EventStatusKey.Ended
    }

internal fun EventCardModel.toCard(): EventCard = EventCard(this)
