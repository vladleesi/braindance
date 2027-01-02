// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import dev.vladleesi.braindanceapp.data.games.KnownGames
import dev.vladleesi.braindanceapp.data.library.LibraryContractException
import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * Profiles as screens use them: the player's own settings, and anyone's public profile. Nothing is kept: a page reads
 * again every time it opens, so a switch turned off shows on the next read, and other people's profile data never
 * reaches storage. Every public read of one tab uses the same page size, as the cursors require.
 *
 * It maps the wire models to domain types and failures to [ProfileProblem]. Cancellation passes through.
 */
class ProfileRepository(
    private val remote: ProfileRemote,
    private val known: KnownGames = KnownGames(),
) {
    private val mutableWrites = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits after the player's own settings were written, so what a screen kept of them is known to be old. */
    val writes: SharedFlow<Unit> = mutableWrites.asSharedFlow()

    suspend fun mine(): ProfileResult<OwnProfile> = call { remote.mine().toOwn() }

    /**
     * Sends only what changed. [displayName] and [bio] are the cleaned texts, and an empty one clears the field. A null
     * argument leaves the stored value alone.
     */
    @Suppress("LongParameterList")
    suspend fun change(
        handle: String? = null,
        displayName: String? = null,
        bio: String? = null,
        isPublic: Boolean? = null,
        showsGames: Boolean? = null,
        showsWishlist: Boolean? = null,
    ): ProfileResult<OwnProfile> =
        call {
            val change =
                ProfileChange(
                    handle = handle,
                    displayName = displayName?.toClearable(),
                    bio = bio?.toClearable(),
                    publicProfile = isPublic,
                    showGames = showsGames,
                    showWishlist = showsWishlist,
                )
            remote.update(change).toOwn().also { mutableWrites.tryEmit(Unit) }
        }

    suspend fun overview(handle: String): ProfileResult<ProfileOverview> =
        call {
            remote.profile(handle).toOverview().also { overview ->
                overview.games?.let { remember(it.playing + it.completed) }
                overview.wishlist?.let { remember(it.games) }
            }
        }

    /** [status] narrows the games to one collection status. The wishlist has its own tab. */
    suspend fun games(
        handle: String,
        status: LibraryStatus?,
        sort: LibrarySort,
        cursor: String?,
    ): ProfileResult<LibraryPage<ProfileGame>> =
        call {
            remote
                .games(
                    handle,
                    status?.apiName,
                    sort.apiName(),
                    cursor,
                    PAGE_SIZE,
                ).toPage()
                .also { remember(it.items) }
        }

    suspend fun wishlist(
        handle: String,
        sort: LibrarySort,
        cursor: String?,
    ): ProfileResult<LibraryPage<ProfileGame>> =
        call { remote.wishlist(handle, sort.apiName(), cursor, PAGE_SIZE).toPage().also { remember(it.items) } }

    suspend fun lists(
        handle: String,
        cursor: String?,
    ): ProfileResult<LibraryPage<ProfileList>> = call { remote.lists(handle, cursor, PAGE_SIZE).toPage() }

    /** One page of a list's games. [LibrarySort.Added] is the order the games were put on the list. */
    suspend fun list(
        handle: String,
        listId: String,
        sort: LibrarySort,
        cursor: String?,
    ): ProfileResult<ProfileListResult> =
        call {
            val order = if (sort == LibrarySort.Added) LIST_ORDER else sort.apiName()
            remote.list(handle, listId, order, cursor, PAGE_SIZE).toResult().also { remember(it.page.items) }
        }

    /** Keeps the names and covers of a profile's [games], so that their pages open with them. */
    private fun remember(games: List<ProfileGame>) {
        games.forEach { known.remember(it.gameId, it.name, it.coverUrl) }
    }

    private suspend fun <T> call(request: suspend () -> T): ProfileResult<T> =
        try {
            ProfileResult.Done(request())
        } catch (error: ProfileException) {
            ProfileResult.Failed(error.problem)
        } catch (error: LibraryContractException) {
            // The answer broke the contract, such as a list with a date that is not a date.
            ProfileResult.Failed(ProfileProblem.Unknown(status = 0, code = null))
        } catch (error: CancellationException) {
            throw error
        }

    private fun String.toClearable() = if (isEmpty()) JsonNull else JsonPrimitive(this)

    private fun LibrarySort.apiName(): String =
        when (this) {
            LibrarySort.Added -> "added"
            LibrarySort.Name -> "name"
            LibrarySort.Release -> "release"
        }

    companion object {
        /** The size of every page, which a cursor binds to: the same on the first page and each one after it. */
        const val PAGE_SIZE = 50

        private const val LIST_ORDER = "list"
    }
}
