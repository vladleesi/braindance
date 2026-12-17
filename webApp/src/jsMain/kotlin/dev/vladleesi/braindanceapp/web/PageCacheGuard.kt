// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.SignedInMarker
import dev.vladleesi.braindanceapp.logger.BLogger

/**
 * Keeps a page the browser restores from its back and forward cache from showing an account that is no longer signed
 * in. A restored page is exactly as it was left, including the account's library and details in memory, while the
 * browser's signed-in flag may have changed since, such as by signing out on another page and pressing Back.
 *
 * Chrome paints the restored page before any of its code runs, so reloading alone leaves the old account on screen
 * until the new document paints. A page that goes into the cache while an account is signed in is therefore hidden as
 * it leaves. When it comes back, it is shown again if the flag still names that account. If the flag is gone or names
 * another account, it stays hidden while the session is dropped from memory, so no request leaves with the old token,
 * and the page is loaded again. A reload leaves no account state behind, which clearing holder by holder could miss.
 *
 * A guest page, a page whose session is not known yet, and a browser whose storage is blocked are never hidden or
 * reloaded, so Back stays instant. A browser that sends no `pageshow` after it kept the page, which WebKit may do when
 * a tab or app is switched, would leave the page hidden. The same check therefore runs when the page becomes visible or
 * takes focus while the guard has it hidden. Nothing leaves the page hidden for good. A page whose account is still
 * signed in is shown on any show or resume. A page the guard hid fails closed: when its account is gone, or cannot be
 * read or compared, it stays hidden, whatever goes wrong while dropping the session or reloading, until the reload
 * replaces it or [RELOAD_GRACE_MILLIS] pass.
 */
internal class PageCacheGuard(
    private val account: () -> AuthState,
    private val marker: () -> SignedInMarker,
    private val dropSession: () -> Unit,
    private val reload: () -> Unit,
    private val pageCache: PageCache,
) {
    private var hidden = false

    /** The page's account is gone and the page was told to load again. Nothing checks it a second time meanwhile. */
    private var reloadPending = false

    /** Starts watching the page. Returns what stops it, and shows the page if it was left hidden. */
    fun start(): () -> Unit {
        val stop = pageCache.listen(::pageHidden, ::pageShown, ::pageResumed)
        return {
            stop()
            reveal()
        }
    }

    private fun pageHidden(persisted: Boolean) {
        if (!persisted || account() !is AuthState.SignedIn) return
        hidden = true
        pageCache.setHidden(true)
    }

    private fun pageShown(persisted: Boolean) {
        if (persisted && !reloadPending) {
            check()
        } else if (!persisted) {
            reveal()
        }
    }

    /**
     * The page is visible or focused again. A browser that kept the page without sending a `pageshow` afterwards would
     * leave it hidden, so a page the guard hid is checked here the same way. A reload already on its way is left alone.
     */
    private fun pageResumed() {
        if (hidden && !reloadPending) check()
    }

    /**
     * Fails closed: a page the guard hid, whose account cannot be read or compared, is treated as gone. A page the
     * guard did not hide has nothing to protect, so an error there changes nothing.
     */
    private fun check() {
        val gone =
            try {
                accountIsGone()
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Throwable,
            ) {
                BLogger.warning(error, message = "A page restored from the cache could not be checked")
                hidden
            }
        if (gone) leave() else reveal()
    }

    /**
     * Fails closed: the page stays hidden whatever goes wrong, and the reload is tried even when dropping the session
     * failed. Only the time limit shows the page again, and only because a page that never reloads must not stay blank.
     */
    private fun leave() {
        reloadPending = true
        hidden = true
        pageCache.setHidden(true)
        attempt("The session of a page restored from the cache could not be dropped", dropSession)
        attempt("A page restored from the cache could not be loaded again", reload)
        pageCache.later(RELOAD_GRACE_MILLIS) {
            reloadPending = false
            reveal()
        }
    }

    private fun attempt(
        failure: String,
        step: () -> Unit,
    ) {
        try {
            step()
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Throwable,
        ) {
            BLogger.warning(error, message = failure)
        }
    }

    private fun accountIsGone(): Boolean {
        val shown = (account() as? AuthState.SignedIn)?.userId ?: return false
        return when (marker()) {
            SignedInMarker.Unreadable -> false
            SignedInMarker.User(shown) -> false
            else -> true
        }
    }

    private fun reveal() {
        if (!hidden) return
        hidden = false
        pageCache.setHidden(false)
    }

    private companion object {
        const val RELOAD_GRACE_MILLIS = 10_000
    }
}
