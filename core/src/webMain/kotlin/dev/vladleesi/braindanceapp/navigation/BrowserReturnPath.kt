// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.browser.window
import org.w3c.dom.Storage

/**
 * The app page a browser returns to after it leaves for a provider's page to sign in or to connect an account. The page
 * that leaves saves its address with [save], and the next page load takes it once with [take].
 *
 * Only one app page's address is kept, in this tab's `sessionStorage`, so it never outlives the tab and never reaches
 * another one. It is checked against the page table on the way in and on the way out: anything that is not the address
 * of an app page, such as an empty, oversized, or absolute value, is never stored or returned. If storage is blocked,
 * nothing is remembered and the return lands on the page the provider names.
 */
class BrowserReturnPath {
    /** Saves [path], an app page's address, and returns whether it was saved. Anything else clears a saved one. */
    fun save(path: String): Boolean {
        val valid = returnPathOrNull(path)
        return storage {
            if (valid == null) it.removeItem(RETURN_PATH_KEY) else it.setItem(RETURN_PATH_KEY, valid)
            valid != null
        } ?: false
    }

    /** The saved address, which is removed by this read; null when there is none or it is not an app page's. */
    fun take(): String? {
        val stored = storage { store -> store.getItem(RETURN_PATH_KEY).also { store.removeItem(RETURN_PATH_KEY) } }
        return returnPathOrNull(stored)
    }

    /** Forgets a saved address, such as when the user comes back from the provider without finishing. */
    fun clear() {
        storage { it.removeItem(RETURN_PATH_KEY) }
    }

    private fun <T> storage(block: (Storage) -> T): T? =
        runCatching { block(window.sessionStorage) }
            .onFailure { BLogger.warning(throwable = it, message = "The page to return to will not be remembered") }
            .getOrNull()

    companion object {
        /** The one `sessionStorage` key this class reads and writes. */
        const val RETURN_PATH_KEY = "braindance.returnTo"

        // The longest app address, a giveaway with the largest ID, has 20 characters.
        internal const val MAX_RETURN_PATH_LENGTH = 64
    }
}

/**
 * The canonical address of the app page at [value], or null when [value] is missing, empty, too long, or not an app
 * page's address, such as an absolute URL, a protocol-relative one, or a path with a query.
 */
fun returnPathOrNull(value: String?): String? {
    if (value.isNullOrEmpty() || value.length > BrowserReturnPath.MAX_RETURN_PATH_LENGTH) return null
    if (!value.startsWith('/')) return null
    return webPathToPage(value)?.toWebPath()
}
