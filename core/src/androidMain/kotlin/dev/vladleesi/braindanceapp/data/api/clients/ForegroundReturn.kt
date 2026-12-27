// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api.clients

import android.app.Activity
import android.app.Application
import android.os.Bundle

/**
 * Tells when the whole app comes back to the foreground after it was in the background, whichever activity instance
 * shows it.
 *
 * The app needs this moment to drop its idle connections ([AndroidConnections.evictIdle]). In the background, Android
 * can freeze the process and the phone can switch networks, so a pooled connection can be dead without OkHttp
 * knowing. The first request after coming back would reuse it and fail only after its timeout, and the screen would
 * stay loading until then.
 *
 * It counts started activities, and a stop that only recreates an activity for a configuration change, such as a
 * rotation, does not count as leaving. [onReturn] runs on the main thread, before the returning activity shows.
 */
class ForegroundReturn(
    private val onReturn: () -> Unit,
) {
    private var started = 0
    private var wasInBackground = false

    fun activityStarted() {
        if (started == 0 && wasInBackground) {
            wasInBackground = false
            onReturn()
        }
        started++
    }

    fun activityStopped(changingConfigurations: Boolean) {
        if (started == 0) return
        started--
        if (started == 0 && !changingConfigurations) wasInBackground = true
    }

    /** Follows every activity of [application]. */
    fun register(application: Application) {
        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) = activityStarted()

                override fun onActivityStopped(activity: Activity) = activityStopped(activity.isChangingConfigurations)

                override fun onActivityCreated(
                    activity: Activity,
                    savedInstanceState: Bundle?,
                ) = Unit

                override fun onActivityResumed(activity: Activity) = Unit

                override fun onActivityPaused(activity: Activity) = Unit

                override fun onActivitySaveInstanceState(
                    activity: Activity,
                    outState: Bundle,
                ) = Unit

                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
    }
}
