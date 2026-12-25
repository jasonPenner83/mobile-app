package io.music_assistant.client.tv

import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import io.music_assistant.client.MainActivity
import io.music_assistant.client.data.display.TvOpener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

/** The activity on the TV, for [TvDisplayService]. */
class TvScreen(private val app: Application) : TvOpener, Application.ActivityLifecycleCallbacks {
    private var activity: WeakReference<Activity>? = null
    private val _canOpen = MutableStateFlow(Settings.canDrawOverlays(app))

    /** Android starts an activity for a background app only with "Display over other apps". */
    override val canOpen: StateFlow<Boolean> = _canOpen.asStateFlow()

    var isInFront = false
        private set

    override fun leave() {
        activity?.get()?.moveTaskToBack(true)
    }

    override fun askToOpen() {
        val target = Uri.fromParts("package", app.packageName, null)
        // Some TVs do not have the first page.
        listOf(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Settings.ACTION_APPLICATION_DETAILS_SETTINGS).firstOrNull {
            try {
                app.startActivity(Intent(it, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity !is MainActivity) return
        this.activity = WeakReference(activity)
        TvDisplayService.start(app)
    }

    override fun onActivityResumed(activity: Activity) {
        _canOpen.value = Settings.canDrawOverlays(app)
        if (activity is MainActivity) isInFront = true
    }

    override fun onActivityPaused(activity: Activity) {
        if (activity is MainActivity) isInFront = false
    }

    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
