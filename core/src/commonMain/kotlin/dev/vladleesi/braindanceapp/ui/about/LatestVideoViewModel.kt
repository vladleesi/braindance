// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.about

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.videos.ChannelVideo
import dev.vladleesi.braindanceapp.data.videos.ChannelVideoRepo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The channel's newest video, for the About page. Nothing is read until [load], which the page calls when the card
 * that shows the video comes near the window, so a visit that never gets there asks for nothing. Clearing the view
 * model cancels a request that is running, so a late answer changes nothing.
 */
class LatestVideoViewModel(
    private val channelVideoRepo: ChannelVideoRepo,
) : ViewModel() {
    private val mutableLatestVideo = MutableStateFlow<ChannelVideo?>(null)

    /** Null before and while the request runs, and for good when there is no video to show: the page shows nothing. */
    val latestVideo: StateFlow<ChannelVideo?> = mutableLatestVideo.asStateFlow()

    private var started = false

    /** Starts the one read. A second call, while it runs or after it, does nothing. */
    fun load() {
        if (started) return
        started = true
        viewModelScope.launch { mutableLatestVideo.value = channelVideoRepo.latestVideo() }
    }
}
