package io.music_assistant.client.carscreen

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import co.touchlab.kermit.Logger
import io.music_assistant.client.carscreen.FullScreenUpdater.ShizukuState
import io.music_assistant.client.isOnSecondaryDisplay
import io.music_assistant.client.ui.compose.home.players.playscreen.PlayScreenHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import kotlin.math.roundToInt

/**
 * The app on the car screen as an Android Auto parked app. On a display other than the phone's own
 * it hides the system bars, opens [CarKeyboard] for text fields, and covers the app while the truck
 * moves ([TruckSpeed]; no reading means parked). It draws no buttons of its own there. On the phone it
 * offers a newer build when [FullScreenUpdater] finds one.
 */
internal class CarScreenMode(private val activity: ComponentActivity) {
    private val playScreen: PlayScreenHost by activity.inject()
    private val log = Logger.withTag("CarScreenMode")
    private val keyboard = CarKeyboard(activity)
    private val inputMethods = activity.getSystemService(InputMethodManager::class.java)
    private var keyboardWasOpen = false
    private var movingReadings = 0
    private var updateOffered = false
    private var updating = false
    private var lastUpdateCheck: Long? = null

    private val cover by lazy {
        TextView(activity).apply {
            setBackgroundColor(Color.BLACK)
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            isClickable = true // Swallows touches while driving.
            addOnTop(this, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
    }

    private val updatePill by lazy {
        pill("", Gravity.TOP or Gravity.CENTER_HORIZONTAL) { update() }
    }

    fun attach() {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch { every(KEYBOARD_POLL_MS) { pollKeyboard() } }
                launch { every(SPEED_POLL_MS) { pollSpeed() } }
                launch { checkForUpdate() }
            }
        }
    }

    private suspend fun every(periodMs: Long, block: suspend () -> Unit) {
        while (true) {
            block()
            delay(periodMs)
        }
    }

    private fun pollKeyboard() {
        val onCar = activity.isOnSecondaryDisplay()
        playScreen.setOnCarDisplay(onCar)
        val driving = cover.visibility == View.VISIBLE
        if (onCar && !driving) keyboard.poll() else keyboard.hide()
        // "Hide" leaves the field focused, and a tap on a focused field does not reopen the keyboard.
        // Without the focus, the next tap does.
        if (keyboardWasOpen && !keyboard.isShowing && inputMethods?.isAcceptingText == true) {
            releaseTextFocus(activity)
        }
        keyboardWasOpen = keyboard.isShowing
        updatePill.showIf(updateOffered && !onCar)
    }

    private suspend fun pollSpeed() {
        if (!activity.isOnSecondaryDisplay()) {
            movingReadings = 0
            cover.showIf(false)
            return
        }
        // Dialogs and Android Auto itself can bring the bars back.
        hideSystemBars()
        val kmh = withContext(Dispatchers.IO) { TruckSpeed.readKmh(activity.applicationContext) }
        movingReadings = when {
            kmh == null || kmh < STOPPED_KMH -> 0
            kmh > MOVING_KMH -> movingReadings + 1
            else -> movingReadings
        }
        val moving = movingReadings >= MOVING_READINGS
        if (moving) {
            cover.text = "Music Assistant is covered while the truck moves " +
                "(${kmh?.roundToInt()} km/h).\nThe music keeps playing."
        }
        cover.showIf(moving)
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private suspend fun checkForUpdate() {
        val now = SystemClock.elapsedRealtime()
        if (updating || lastUpdateCheck?.let { now - it < UPDATE_CHECK_MS } == true) return
        runCatching { FullScreenUpdater.newerBuild(activity) }
            .onSuccess { build ->
                lastUpdateCheck = now
                build?.let { showUpdate("⟳ Update to build $it") }
            }
            .onFailure {
                if (it is CancellationException) throw it
                log.w(it) { "Update check failed" }
            }
    }

    private fun showUpdate(text: String) {
        updatePill.text = text
        updateOffered = true
    }

    private fun update() {
        if (updating) return
        when (FullScreenUpdater.shizukuState()) {
            ShizukuState.NOT_RUNNING -> showUpdate("Start Shizuku on the phone, then tap here again")

            ShizukuState.NEEDS_PERMISSION -> {
                showUpdate("Allow Shizuku on the phone")
                FullScreenUpdater.requestShizuku { granted ->
                    activity.runOnUiThread {
                        if (granted) update() else showUpdate("Shizuku wasn't allowed. Tap to try again")
                    }
                }
            }

            ShizukuState.READY -> install()
        }
    }

    private fun install() {
        updating = true
        showUpdate("Starting the download…")
        activity.lifecycleScope.launch {
            try {
                FullScreenUpdater.install(activity.applicationContext) { percent ->
                    activity.runOnUiThread {
                        showUpdate(if (percent < 100) "Downloading… $percent%" else "Installing… the app will close")
                    }
                }
                showUpdate("Updated. Close and reopen the app")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.w(e) { "Update failed" }
                showUpdate("Update failed: ${e.message}. Tap to try again")
            } finally {
                updating = false
            }
        }
    }

    private fun pill(label: String, place: Int, onClick: () -> Unit) = TextView(activity).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 16f
        isFocusable = false // Focus stays on the text field.
        setPadding(dp(16), dp(10), dp(16), dp(10))
        background = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(PILL_COLOR)
        }
        setOnClickListener { onClick() }
        addOnTop(
            this,
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, place).apply {
                setMargins(dp(12), dp(12), dp(12), dp(12))
            },
        )
    }

    private fun addOnTop(view: View, params: FrameLayout.LayoutParams) {
        view.visibility = View.GONE
        activity.addContentView(view, params)
    }

    private fun View.showIf(shown: Boolean) {
        if (shown && visibility != View.VISIBLE) bringToFront()
        visibility = if (shown) View.VISIBLE else View.GONE
    }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).roundToInt()

    private companion object {
        const val KEYBOARD_POLL_MS = 300L
        const val SPEED_POLL_MS = 1_000L
        const val UPDATE_CHECK_MS = 30 * 60 * 1_000L
        const val MOVING_KMH = 15.0
        const val STOPPED_KMH = 8.0
        const val MOVING_READINGS = 3
        const val PILL_COLOR = 0xE6303846.toInt()
    }
}

/**
 * Takes the focus from the text field. The container has to take it, because a plain clearFocus()
 * goes straight back to the field.
 */
internal fun releaseTextFocus(activity: Activity) {
    activity.findViewById<View>(android.R.id.content)?.apply {
        isFocusableInTouchMode = true
        requestFocus()
    }
}
