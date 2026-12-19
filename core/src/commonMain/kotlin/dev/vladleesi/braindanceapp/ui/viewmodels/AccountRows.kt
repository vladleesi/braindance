// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

/**
 * What the Account page lists, decided once for every platform: which rows exist, in what order, and what each one
 * offers. The screens only give these kinds their words and draw them, so Android, iOS and the web cannot disagree
 * about a row. It holds no text: each screen writes its own, and writes dates with `formatShortDate()`.
 */
data class AccountRows(
    val heading: AccountHeading,
    val methods: List<AccountMethodRow>,
    val security: List<AccountSecurityRow>,
    val passkeys: AccountPasskeys,
    val devices: List<AccountDeviceRow>,
)
