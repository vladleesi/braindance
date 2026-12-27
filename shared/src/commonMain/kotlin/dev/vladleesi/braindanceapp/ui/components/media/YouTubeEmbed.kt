// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components.media

import dev.vladleesi.braindanceapp.ui.game.GameMedia
import dev.vladleesi.braindanceapp.ui.game.YOUTUBE_EMBED_ORIGIN

/*
 * YouTube's privacy-enhanced player, as the gallery's preview embeds it. Every address and page here is built from a
 * video ID that toYouTubeIdOrNull validated, so nothing from the API is interpolated into a URL, HTML, or script.
 */

/**
 * The address Android's and iOS's web views load the player page as: this environment's web app. YouTube requires an
 * embedding page to identify itself; the page is the app's own, with no content from that address.
 */
internal fun playerPageBaseUrl(webOrigin: String): String = "${webOrigin.ifEmpty { PLAYER_PAGE_FALLBACK_ORIGIN }}/"

/** Builds without a configured web app still identify the player page, as a local page. */
private const val PLAYER_PAGE_FALLBACK_ORIGIN = "https://localhost"

/**
 * The address the player page navigates to when the video cannot play, such as when its owner does not allow
 * embedding or YouTube cannot be reached. The web views intercept it instead of loading it, so the page signals the
 * failure once, without a JavaScript interface or polling.
 */
internal const val PLAYER_ERROR_URL = "braindance-player:error"

/**
 * The page Android's and iOS's web views load for this video. It uses YouTube's IFrame Player API with the
 * privacy-enhanced host, plays at once (the user pressed play to create it), and keeps YouTube's own fullscreen button
 * off, which needs native support the web views lack. Its policy allows only YouTube's API script and player frame.
 * A failure navigates to [PLAYER_ERROR_URL].
 */
internal fun GameMedia.YouTubeVideo.playerPageHtml(): String =
    """
    <!DOCTYPE html>
    <html>
    <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
    <meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline' https://www.youtube.com; frame-src $YOUTUBE_EMBED_ORIGIN; style-src 'unsafe-inline'">
    <style>html, body, #player { margin: 0; width: 100%; height: 100%; overflow: hidden; background: #000; }</style>
    </head>
    <body>
    <div id="player"></div>
    <script>
    var braindanceFailed = false;
    function braindanceFail() {
      if (braindanceFailed) return;
      braindanceFailed = true;
      window.location.href = '$PLAYER_ERROR_URL';
    }
    function onYouTubeIframeAPIReady() {
      new YT.Player('player', {
        host: '$YOUTUBE_EMBED_ORIGIN',
        videoId: '$youTubeId',
        width: '100%',
        height: '100%',
        playerVars: { autoplay: 1, playsinline: 1, rel: 0, fs: 0 },
        events: {
          onReady: function (event) { event.target.playVideo(); },
          onError: braindanceFail
        }
      });
    }
    </script>
    <script src="https://www.youtube.com/iframe_api" onerror="braindanceFail()"></script>
    </body>
    </html>
    """.trimIndent()
