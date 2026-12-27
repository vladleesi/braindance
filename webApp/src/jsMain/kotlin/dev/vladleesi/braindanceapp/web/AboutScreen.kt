// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.videos.ChannelVideo
import dev.vladleesi.braindanceapp.data.videos.ChannelVideoRepo
import dev.vladleesi.braindanceapp.ui.about.LatestVideoViewModel
import dev.vladleesi.braindanceapp.ui.game.GameMedia
import dev.vladleesi.braindanceapp.ui.game.MediaPosition
import kotlin.js.JsExport

/** The newest video of Braindance's YouTube channel: its [title] in plain text and its [media] still and address. */
@JsExport
class LatestVideoView internal constructor(
    val title: String,
    val media: MediaItem,
)

/**
 * The About page. It holds the channel's newest video, which stays null when there is none to show and until the page
 * asks for it with [loadLatestVideo]. Opening the screen sends no request.
 */
@JsExport
class AboutScreen internal constructor(
    channelVideoRepo: ChannelVideoRepo,
    private val origins: WebOrigins,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("about") { LatestVideoViewModel(channelVideoRepo) }
    private val view = DerivedView(viewModel.latestVideo.value, ::toView)

    /** Null until the video arrives, and for good when the channel has none or the request fails. */
    val latestVideo: Observable<LatestVideoView?> = view.observable

    init {
        view.follow(viewModel.viewModelScope, viewModel.latestVideo)
    }

    /** Asks for the video, once: the page calls it when the channel card comes near the window. */
    fun loadLatestVideo() = viewModel.load()

    fun dispose() = scope.dispose()

    private fun toView(latest: ChannelVideo?): LatestVideoView? =
        latest?.let {
            LatestVideoView(it.title, MediaItem(GameMedia.YouTubeVideo(it.id), SINGLE_ITEM, origins.pageOrigin))
        }
}

private val SINGLE_ITEM = MediaPosition(number = 1, count = 1)
