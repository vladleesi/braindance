// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

/**
 * The identity of the session in this page or process, read when a request begins. It changes with every sign-in,
 * cookie adoption, sign-out, refusal, drop and replacement, and not with a rotation of the same account. A token is
 * handed out only to a caller whose key is still the session's, so a request that began for one account never carries
 * the token of an account that signed in later (the session guard, D23).
 */
class SessionKey internal constructor(
    internal val generation: Long,
) {
    override fun equals(other: Any?): Boolean = other is SessionKey && other.generation == generation

    override fun hashCode(): Int = generation.hashCode()

    override fun toString(): String = "SessionKey($generation)"

    companion object {
        /** The key of a source that does not tell sessions apart. */
        val UNBOUND = SessionKey(-1)
    }
}

/**
 * What a store that other pages share names as signed in, read fresh each time. The browser's flag is one: every tab
 * of the site reads and writes it. An app's store is [NotShared], since one process holds one session.
 */
sealed interface SharedAccount {
    /** Nothing else reads this store, so there is nothing to disagree with. */
    object NotShared : SharedAccount

    /** The store names nobody: the session ended here or in another page. */
    object None : SharedAccount

    /** The store cannot be read, so it says nothing either way. */
    object Unreadable : SharedAccount

    /** The store names [userId] as signed in. */
    class Named(
        val userId: String,
    ) : SharedAccount
}

/**
 * Something that must know when this page's account was replaced under it, such as the page's guard in the browser,
 * which hides the page and loads it again. The session manager calls it from inside its own lock, before it publishes
 * the new state, so an implementation never suspends, takes a lock, or reads the session. It is called once per
 * replacement and never while registering.
 */
fun interface SessionReplacedListener {
    fun accountReplaced()
}
