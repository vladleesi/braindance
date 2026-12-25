// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.logger.BLogger

private const val LOG_TAG = "DeviceAuth"

/**
 * The exception for a failure of the device's own Google or passkey sheet. Debug builds log the fixed detail code,
 * never [cause] or its message, which can hold an address or a token. Release builds log nothing, as [BLogger] is off.
 */
internal fun deviceFailure(
    flow: String,
    problem: AuthProblem,
    cause: Throwable? = null,
): AuthException {
    (problem as? AuthProblem.OnDevice)?.detail?.let { detail ->
        BLogger.debug(tag = LOG_TAG, message = "$flow failed on this device: $detail")
    }
    return AuthException(problem, cause)
}
