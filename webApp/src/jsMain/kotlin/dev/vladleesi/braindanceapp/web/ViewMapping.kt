// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.shareUrl
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.MoreResults
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.events.EventCardModel
import dev.vladleesi.braindanceapp.ui.events.EventStatus
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.ParentPlatformType
import dev.vladleesi.braindanceapp.utils.largeCoverUrlAtOrNull
import dev.vladleesi.braindanceapp.utils.toSafeExternalUrl
import io.ktor.http.URLProtocol
import io.ktor.http.Url

/**
 * The three origins the views are built against, and the two checks that use them: whether an image address is safe to
 * load, and the share link of a page. [apiBaseUrl] gives the API's origin, whose own image addresses are allowed beside
 * HTTPS ones (an API run locally serves plain HTTP). [webOrigin] is the web app's public origin for share links.
 * [pageOrigin] is the origin of the page that runs, which YouTube's player answers to.
 */
internal class WebOrigins(
    apiBaseUrl: String,
    val webOrigin: String,
    val pageOrigin: String,
) {
    private val apiOrigin: String? = originOf(apiBaseUrl)

    /** [url] when it is safe to load as an image: HTTPS without credentials, or on the configured API's origin. */
    fun imageUrl(url: String?): String? {
        val candidate = url?.trim()?.takeIf(String::isNotEmpty) ?: return null
        candidate.toSafeExternalUrl()?.let { return it }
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

// The cover sizes below the 720p one that cards request, smallest first. TypeScript knows each one's width.
private val coverLadder =
    listOf(
        CoverSize.COVER_SMALL_2X to ImageSize.CoverSmall2x,
        CoverSize.COVER_BIG to ImageSize.CoverBig,
    )

/**
 * An IGDB cover at the 720p size the app requests, with the addresses of IGDB's smaller sizes for narrow cards. Only a
 * cover that passed the safe-link check gets any, and each address is derived from it here: TypeScript formats these
 * addresses into `srcset` lists and never builds one. A cover that is not IGDB's has the one address and no sizes.
 */
internal fun coverSources(url: String?): ImageSources? {
    val src = url?.takeIf(String::isNotEmpty)?.toSafeExternalUrl() ?: return null
    val smaller =
        coverLadder
            .mapNotNull { (size, key) -> src.largeCoverUrlAtOrNull(size)?.let { ImageVariant(key, it) } }
            .takeIf { it.size == coverLadder.size }
            .orEmpty()
    val variants = if (smaller.isEmpty()) smaller else smaller + ImageVariant(ImageSize.CoverP720, src)
    return ImageSources(src, variants.toTypedArray())
}

/**
 * An event's logo at the two sizes its cards and its page need, in place of the original the app model names, which is
 * up to 2 MB. Both keep the logo's shape: IGDB's screenshot and double logo sizes crop a square one to 16:9. A logo
 * that is not at IGDB's original size has the one address and no sizes.
 */
internal fun eventLogoSources(url: String?): ImageSources? {
    val src = url?.takeIf(String::isNotEmpty)?.toSafeExternalUrl() ?: return null
    val original = "/${CoverSize.ORIGINAL.size}/"
    if (original !in src) return ImageSources(src)
    val large = src.replace(original, "/${CoverSize.P_720.size}/")
    return ImageSources(
        src = large,
        variants =
            arrayOf(
                ImageVariant(ImageSize.EventLogoBig2x, src.replace(original, "/${CoverSize.COVER_BIG.size}_2x/")),
                ImageVariant(ImageSize.EventLogoP720, large),
            ),
    )
}

/** An image with one size, such as a giveaway's from the API. */
internal fun WebOrigins.singleImage(url: String?): ImageSources? = imageUrl(url)?.let { ImageSources(it) }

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

internal fun WebOrigins.giveawayCard(model: GiveawayItemModel): GiveawayCard = GiveawayCard(model, this)

internal fun EventStatus.toKey(): EventStatusKey =
    when (this) {
        EventStatus.LIVE -> EventStatusKey.Live
        EventStatus.UPCOMING -> EventStatusKey.Upcoming
        EventStatus.ENDED -> EventStatusKey.Ended
    }

internal fun EventCardModel.toCard(): EventCard = EventCard(this)
