// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.AppCheckToken
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import dev.vladleesi.braindanceapp.data.auth.ClientAttestation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Firebase App Check for the API: Play Integrity in release and staging builds, the debug provider in debug builds
 * (its library is a debug-only dependency, so release builds cannot contain it). Null when the build has no Firebase
 * configuration; requests then carry no attestation, and the backend decides per its App Check mode.
 */
internal fun appCheckAttestation(
    context: Context,
    debugBuild: Boolean,
): ClientAttestation? {
    if (FirebaseApp.getApps(context).isEmpty()) return null
    val appCheck = FirebaseAppCheck.getInstance()
    appCheck.installAppCheckProviderFactory(
        (if (debugBuild) debugProviderFactory() else null) ?: PlayIntegrityAppCheckProviderFactory.getInstance(),
    )
    return ClientAttestation { limitedUse ->
        val task = if (limitedUse) appCheck.limitedUseAppCheckToken else appCheck.getAppCheckToken(false)
        task.awaitOrNull()?.token
    }
}

/** The debug provider, present only in debug builds; it prints a token to register in the Firebase console. */
private fun debugProviderFactory(): AppCheckProviderFactory? =
    runCatching {
        Class
            .forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory")
            .getMethod("getInstance")
            .invoke(null) as AppCheckProviderFactory
    }.getOrNull()

/** A failed attestation sends no header rather than failing the request: the backend's mode decides. */
private suspend fun Task<AppCheckToken>.awaitOrNull(): AppCheckToken? =
    suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { done -> continuation.resume(if (done.isSuccessful) done.result else null) }
    }
