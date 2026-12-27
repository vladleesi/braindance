// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import dev.vladleesi.braindanceapp.data.library.GameRelease
import dev.vladleesi.braindanceapp.data.library.LibraryContractException
import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ReleaseDate
import dev.vladleesi.braindanceapp.data.library.parseDay
import dev.vladleesi.braindanceapp.data.library.toDate
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.toCoverUrl
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format.MonthNames

internal fun MyProfile.toOwn(): OwnProfile =
    OwnProfile(handle, displayName, bio, publicProfile, showGames, showWishlist, hidden)

internal fun PublicProfile.toOverview(): ProfileOverview =
    ProfileOverview(
        header = ProfileHeader(handle, displayName ?: handle, bio, joinedLabel(joined)),
        games =
            games?.let {
                ProfileOverview.Games(
                    it.counts,
                    it.playing.map(PublicGame::toGame),
                    it.completed.map(PublicGame::toGame),
                )
            },
        wishlist = wishlist?.let { ProfileOverview.Wishlist(it.count, it.items.map(PublicGame::toGame)) },
        listCount = lists.count,
        lists = lists.items.map(PublicListCard::toList),
    )

internal fun PublicGamesPage.toPage(): LibraryPage<ProfileGame> =
    LibraryPage(items.map(PublicGame::toGame), total.toCount(), nextCursor)

internal fun PublicListsPage.toPage(): LibraryPage<ProfileList> =
    LibraryPage(items.map(PublicListCard::toList), total.toCount(), nextCursor)

internal fun PublicListPage.toResult(): ProfileListResult =
    ProfileListResult(list?.toList(), LibraryPage(items.map(PublicGame::toGame), total.toCount(), nextCursor))

private fun PublicGame.toGame(): ProfileGame =
    ProfileGame(
        gameId = igdbGameId,
        name = name,
        coverUrl = cover?.url?.toCoverUrl(CoverSize.P_720),
        release = release.toDateOrNull(),
        status = status?.let(LibraryStatus::fromApiName),
    )

// A release the client cannot read is left out: a public page never fails for one date.
private fun GameRelease?.toDateOrNull(): ReleaseDate? =
    try {
        this?.toDate()
    } catch (error: LibraryContractException) {
        null
    }

private fun PublicListCard.toList(): ProfileList =
    ProfileList(
        id,
        name,
        description,
        gameCount,
        updatedOn.toDay(),
        covers.mapNotNull {
            it.url?.toCoverUrl(CoverSize.P_720)
        },
    )

// A short ID is believed only when it is the first characters of the list's own ID: any other text is left out.
private fun PublicList.toList(): ProfileList =
    ProfileList(
        id,
        name,
        description,
        gameCount,
        updatedOn.toDay(),
        emptyList(),
        shortId?.takeIf { it.length == LibraryRules.SHORT_ID_LENGTH && id.startsWith(it) },
    )

private fun String.toDay(): LocalDate = parseDay(this) ?: throw LibraryContractException("A list date is not a date")

private fun Long.toCount(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

/** "March 2026" for "2026-03". Text that is not a month is shown as it came. */
private fun joinedLabel(month: String): String {
    val parts = month.split('-')
    val year = parts.getOrNull(0)?.takeIf { it.length == YEAR_DIGITS }?.toIntOrNull()
    val number = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..MONTHS }
    return if (parts.size == 2 && year != null && number != null) {
        "${MonthNames.ENGLISH_FULL.names[number - 1]} $year"
    } else {
        month
    }
}

private const val YEAR_DIGITS = 4
private const val MONTHS = 12
