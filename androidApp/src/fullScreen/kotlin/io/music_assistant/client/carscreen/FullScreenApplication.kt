package io.music_assistant.client.carscreen

import android.app.Activity
import android.os.Bundle
import io.music_assistant.client.MainActivity
import io.music_assistant.client.MyApplication
import io.music_assistant.client.di.playScreenModule

/** The normal app, plus [CarScreenMode] on its main activity. */
class FullScreenApplication : MyApplication() {
    override val extraModules = arrayOf(playScreenModule())

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                (activity as? MainActivity)?.let { CarScreenMode(it).attach() }
            }

            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
