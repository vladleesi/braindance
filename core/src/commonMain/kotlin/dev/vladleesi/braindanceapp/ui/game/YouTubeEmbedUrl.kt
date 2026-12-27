// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import io.ktor.http.encodeURLParameter

/** The origin of YouTube's privacy-enhanced player; the only frame the app embeds. */
const val YOUTUBE_EMBED_ORIGIN = "https://www.youtube-nocookie.com"

/**
 * The embed address for the Web, for a page at [pageOrigin]. It plays once loaded, which happens only after the user
 * presses play. YouTube's player shows its own message, with a link to YouTube, for a video it cannot play. It opens
 * YouTube's message channel to [pageOrigin] alone, through which the page learns whether the video plays and asks it
 * to play or pause.
 */
fun GameMedia.YouTubeVideo.webEmbedUrl(pageOrigin: String): String =
    "$YOUTUBE_EMBED_ORIGIN/embed/$youTubeId?autoplay=1&rel=0&playsinline=1&enablejsapi=1" +
        "&origin=${pageOrigin.encodeURLParameter()}"
