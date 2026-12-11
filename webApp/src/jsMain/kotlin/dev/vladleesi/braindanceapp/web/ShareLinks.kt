// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import io.ktor.http.encodeURLParameter

/** A place a link can be shared to when the browser has no share sheet. */
@JsExport
enum class ShareTargetKind {
    Email,
    X,
    Bluesky,
    Reddit,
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
     * The places [url] can be shared, with [text] as the message, or none when [url] is not a link to this web app,
     * so only the links the views give out are shared.
     */
    fun targets(
        url: String,
        text: String,
    ): Array<ShareTarget> {
        if (webOrigin.isEmpty() || !url.startsWith("$webOrigin/")) return emptyArray()
        val link = url.encodeURLParameter()
        val message = text.encodeURLParameter()
        return arrayOf(
            ShareTarget(ShareTargetKind.Email, "mailto:?subject=$message&body=$link"),
            ShareTarget(ShareTargetKind.X, "https://x.com/intent/post?text=$message&url=$link"),
            ShareTarget(ShareTargetKind.Bluesky, "https://bsky.app/intent/compose?text=$message%20$link"),
            ShareTarget(ShareTargetKind.Reddit, "https://www.reddit.com/submit?url=$link&title=$message"),
        )
    }
}
