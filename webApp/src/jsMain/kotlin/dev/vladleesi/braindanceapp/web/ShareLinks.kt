// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.kmpsharekit.ShareKit
import dev.vladleesi.kmpsharekit.ShareRequest
import dev.vladleesi.kmpsharekit.ShareResult
import io.ktor.http.encodeURLParameter

/** A place a link can be shared to when the browser has no share sheet. */
@JsExport
enum class ShareTargetKind {
    Email,
    X,
    Bluesky,
    Reddit,
}

/** What the system share sheet did with a link. */
@JsExport
enum class ShareSheetResult {
    /** The sheet took the link. The browser cannot say whether it was sent. */
    Shared,

    /** The user closed the sheet, or it had nowhere to share to. The browser reports both the same way. */
    Cancelled,

    /** There is no sheet, or it could not open, so the page offers its own ways to share. */
    Unavailable,
}

/** Where [kind] opens, with the link and its text filled in. */
@JsExport
class ShareTarget internal constructor(
    val kind: ShareTargetKind,
    val url: String,
)

/**
 * Share addresses for a page of the web app, for browsers without a share sheet: an email draft and each network's
 * documented compose page. Each address opens a draft the user still sends, and none of the networks loads until the
 * user picks it.
 */
@JsExport
class ShareLinks internal constructor(
    private val webOrigin: String,
) {
    /**
     * Opens the system share sheet through ShareKit with [url] and [text] as its title, and reports the outcome to
     * [onResult] once. Call it directly from the click that asks to share: browsers open the sheet only during a user
     * gesture. A link that is not to this web app is [ShareSheetResult.Unavailable], as in [targets].
     */
    fun openSheet(
        url: String,
        text: String,
        onResult: (ShareSheetResult) -> Unit,
    ) {
        if (!isWebAppLink(url)) {
            onResult(ShareSheetResult.Unavailable)
            return
        }
        ShareKit.share(ShareRequest(url = url, title = text)) { result ->
            onResult(
                when (result) {
                    ShareResult.Completed, ShareResult.Launched -> ShareSheetResult.Shared
                    ShareResult.Cancelled, ShareResult.CancelledOrUnavailable -> ShareSheetResult.Cancelled
                    is ShareResult.Failed -> ShareSheetResult.Unavailable
                },
            )
        }
    }

    /**
     * The places [url] can be shared, with [text] as the message, or none when [url] is not a link to this web app,
     * so only the links the views give out are shared.
     */
    fun targets(
        url: String,
        text: String,
    ): Array<ShareTarget> {
        if (!isWebAppLink(url)) return emptyArray()
        val link = url.encodeURLParameter()
        val message = text.encodeURLParameter()
        return arrayOf(
            ShareTarget(ShareTargetKind.Email, "mailto:?subject=$message&body=$link"),
            ShareTarget(ShareTargetKind.X, "https://x.com/intent/post?text=$message&url=$link"),
            ShareTarget(ShareTargetKind.Bluesky, "https://bsky.app/intent/compose?text=$message%20$link"),
            ShareTarget(ShareTargetKind.Reddit, "https://www.reddit.com/submit?url=$link&title=$message"),
        )
    }

    private fun isWebAppLink(url: String): Boolean = webOrigin.isNotEmpty() && url.startsWith("$webOrigin/")
}
