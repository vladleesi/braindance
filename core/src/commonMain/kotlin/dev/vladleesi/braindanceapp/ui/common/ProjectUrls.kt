// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.common

import io.ktor.http.encodeURLParameter

/** The project's public addresses: its repository, data providers, community, legal pages, and support. */
object ProjectUrls {
    const val DEVELOPER_GITHUB = "https://github.com/vladleesi"
    const val REPOSITORY = "$DEVELOPER_GITHUB/braindance"
    const val IGDB = "https://www.igdb.com/"
    const val GAMERPOWER = "https://www.gamerpower.com/"
    const val RELEASES = "$REPOSITORY/releases"
    const val THREADS = "https://www.threads.com/@braindancegg"
    const val X = "https://x.com/braindancegg"
    const val BLUESKY = "https://bsky.app/profile/braindancegg.com"
    const val REDDIT = "https://www.reddit.com/r/BraindanceGG/"
    const val DISCORD = "https://discord.gg/XawnYAVdzj"
    const val PRIVACY_POLICY = "https://braindancegg.com/privacy/"
    const val TERMS = "https://braindancegg.com/terms/"

    // A placeholder with the handle the design names, until the owner confirms the channel's address.
    const val YOUTUBE = "https://www.youtube.com/@braindancegg"

    // The README's License section explains the app's license and links the third-party notices, as the site's footer
    // does.
    const val LICENSES = "$REPOSITORY#-license"
    const val THIRD_PARTY_NOTICES = "$REPOSITORY/blob/master/THIRD_PARTY_NOTICES.md"

    /** The public address for questions and problems with the apps. */
    const val SUPPORT_EMAIL = "support@braindancegg.com"
    const val SUPPORT_MAIL = "mailto:$SUPPORT_EMAIL"

    /** A `mailto:` link to support with [subject] and [body], each percent-encoded for the link. */
    fun supportMail(
        subject: String,
        body: String,
    ): String = "$SUPPORT_MAIL?subject=${subject.encodeURLParameter()}&body=${body.encodeURLParameter()}"
}
