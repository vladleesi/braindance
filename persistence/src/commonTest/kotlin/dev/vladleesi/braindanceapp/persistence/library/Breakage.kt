// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

/**
 * How a change's answer breaks the contract, for the changes of the real API that always carry state or a result.
 * [apply] says whether the server applied the change before answering.
 */
internal class Breakage(
    val kind: Kind,
    val apply: Boolean,
) {
    enum class Kind {
        /** `applied` without the entry, list or item. */
        AppliedWithoutState,

        /** `ignored` without the entry, list or item. */
        IgnoredWithoutState,

        /** The change was applied and the answer says `ignored`, with the state. */
        IgnoredWithState,

        /** An outcome this app does not know, with the state. */
        UnknownOutcome,

        /** No result for the change at all. */
        MissingResult,
    }
}
