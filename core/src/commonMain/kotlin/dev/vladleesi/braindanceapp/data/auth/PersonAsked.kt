// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Marks work a person asked for just now, such as Try again or an account command, as opposed to a screen loading by
 * itself. [SessionManager] lets such a call refresh during the short pause after a failed refresh, though never during
 * a pause the server asked for. It travels with the coroutine, through the HTTP client's auth plugin, whose send hook
 * runs in the calling coroutine. If it were lost on the way, the pause would simply apply.
 */
internal object PersonAsked : AbstractCoroutineContextElement(PersonAsked.Key) {
    /** The key under which the marker sits in a coroutine context. */
    object Key : CoroutineContext.Key<PersonAsked>
}
