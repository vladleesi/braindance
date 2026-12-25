// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

/** Digits in an email or authenticator code. */
const val CODE_LENGTH = 6

/** The backend accepts 128; the field allows more so its own "too long" answer can explain, not silent truncation. */
const val MAX_SECRET_LENGTH = 256
const val MAX_RECOVERY_CODE_LENGTH = 64
const val MAX_NAME_LENGTH = 100

/** The backend's minimum, for the live check; it counts after normalizing and is the one that decides. */
const val MIN_PASSWORD_LENGTH = 15
