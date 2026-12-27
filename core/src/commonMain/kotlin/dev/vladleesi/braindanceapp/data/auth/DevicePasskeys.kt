// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

/**
 * Which of the account's passkeys this device is known to hold, as the backend's opaque passkey IDs and nothing else:
 * no credential IDs, keys, names, or addresses. A passkey is on this device when this device just created it, or when
 * the platform refused a second one because it already holds one of the account's.
 *
 * The IDs only decide whether Account offers "Add passkey" again. They are never sent anywhere and never allow or
 * skip anything: the backend's exclude list and step-up stay the only enforcement, so a stale or tampered value can at
 * worst show or hide that row. They live with the session ([StoredSession.passkeyIds]) and go with it.
 */
internal object DevicePasskeys {
    /** At most this many IDs are kept. The oldest are dropped first. */
    const val MAX_IDS = 20

    private const val MAX_ID_LENGTH = 64

    /** The IDs the backend issues are UUIDs: letters, digits, and hyphens. Anything else is not one of them. */
    private fun String.isPasskeyId() =
        length in 1..MAX_ID_LENGTH && all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' }

    /** [ids] without anything that is not a passkey ID or is repeated, newest [MAX_IDS] only. Never throws. */
    fun sanitize(ids: List<String>?): List<String> =
        ids
            .orEmpty()
            .filter { it.isPasskeyId() }
            .distinct()
            .takeLast(MAX_IDS)

    /** [known] with [added] as the newest. */
    fun remember(
        known: List<String>,
        added: Collection<String>,
    ): List<String> = sanitize(known.filterNot { it in added } + added)

    /**
     * What stays remembered after a list that was read successfully. When any remembered passkey is no longer listed,
     * such as one removed from another device, nothing is known about this device any more, so all of it is dropped
     * and Account offers adding again. A failed read must never call this.
     */
    fun prune(
        known: List<String>,
        listed: Collection<String>,
    ): List<String> = if (known.all { it in listed }) known else emptyList()
}
