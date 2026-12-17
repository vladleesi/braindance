// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import kotlin.js.JsExport

/** What the browser's signed-in flag holds. */
@JsExport
enum class StoredAccountKind {
    /** There is no flag: nobody is signed in on this browser. */
    None,

    /** The flag names [StoredAccount.userId]. */
    User,

    /** The flag cannot be read, as when storage is blocked. That is not the same as gone. */
    Unreadable,
}
