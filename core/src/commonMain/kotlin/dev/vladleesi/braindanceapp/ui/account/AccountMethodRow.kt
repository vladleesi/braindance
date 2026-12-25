// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.data.auth.NativeProvider

/**
 * A way to sign in: email, or a provider. [title], [detail] and [action] are kinds for the screen to put words to.
 * [address] is set only when [detail] is [Detail.Address]. [identityId] is set only when the method is connected, and
 * is what Remove unlinks.
 */
data class AccountMethodRow(
    val method: Method,
    val title: Title,
    val detail: Detail,
    val address: String?,
    val action: Action,
    val identityId: String?,
) {
    /** The method. [provider] is the provider that connects it, null for email. */
    enum class Method(
        val provider: NativeProvider?,
    ) {
        Email(null),
        Google(NativeProvider.Google),
        Apple(NativeProvider.Apple),
    }

    enum class Title {
        EmailAndPassword,
        EmailNoPassword,
        Google,
        Apple,
    }

    enum class Detail {
        /** The connected address, in [address]. */
        Address,

        /** Connected, with no address to show. */
        Connected,
        NotConnected,
        NotAdded,
    }

    enum class Action {
        AddEmail,
        SetPassword,
        ChangePassword,
        Connect,
        Remove,
    }
}
