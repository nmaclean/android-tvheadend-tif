package com.nmaclean.livetv

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import java.lang.ref.WeakReference

/**
 * Application class that:
 * 1. Keeps the TV screen on whenever any activity is in the foreground.
 * 2. Gracefully shuts down the app's activities after being in the background for 5 minutes
 *    (e.g., when switching to Jellyfin or YouTube).
 */
class LiveTvApplication : Application() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var startedActivityCount = 0
    private val activeActivities = mutableListOf<WeakReference<Activity>>()

    private val backgroundShutdownRunnable = Runnable {
        if (startedActivityCount == 0) {
            activeActivities.forEach { ref ->
                ref.get()?.let { activity ->
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        activity.finishAndRemoveTask()
                    }
                }
            }
            activeActivities.clear()
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                activeActivities.add(WeakReference(activity))
            }

            override fun onActivityStarted(activity: Activity) {
                startedActivityCount++
                mainHandler.removeCallbacks(backgroundShutdownRunnable)
            }

            override fun onActivityResumed(activity: Activity) {
                activity.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }

            override fun onActivityPaused(activity: Activity) {
                activity.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
                if (startedActivityCount == 0) {
                    mainHandler.removeCallbacks(backgroundShutdownRunnable)
                    mainHandler.postDelayed(backgroundShutdownRunnable, BACKGROUND_SHUTDOWN_DELAY_MS)
                }
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

            override fun onActivityDestroyed(activity: Activity) {
                activeActivities.removeAll { it.get() == null || it.get() === activity }
            }
        })
    }

    companion object {
        private const val BACKGROUND_SHUTDOWN_DELAY_MS = 5 * 60 * 1000L
    }
}
