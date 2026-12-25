// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

private const val SECONDS_PER_MINUTE = 60

/** Seconds as `m:ss`, such as the sign-in code's resend countdown, the same on every platform. */
fun Int.asClock(): String = "${this / SECONDS_PER_MINUTE}:${(this % SECONDS_PER_MINUTE).toString().padStart(2, '0')}"
