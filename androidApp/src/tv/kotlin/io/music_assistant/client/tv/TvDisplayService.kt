package io.music_assistant.client.tv

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import co.touchlab.kermit.Logger
import io.music_assistant.client.MainActivity
import io.music_assistant.client.R
import io.music_assistant.client.data.display.TvDisplay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Keeps the TV connected to the server while another app is open, so the TV stays in the lists of the
 * server. It opens the app when the server sends music or a dashboard, and leaves again.
 */
class TvDisplayService : Service() {
    private val display: TvDisplay by inject()
    private val screen: TvScreen by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wifiLock: WifiManager.WifiLock? = null

    /** Whether the app is in front because the server asked for it, and not a user. */
    private var openedByServer = false

    override fun onCreate() {
        super.onCreate()
        val notification = notification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        @Suppress("DEPRECATION")
        wifiLock = applicationContext.getSystemService(WifiManager::class.java)
            ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "MusicAssistant:display")
            ?.apply { acquire() }
        scope.launch {
            display.commands.collect {
                when (it) {
                    TvDisplay.Command.SHOW -> open()
                    TvDisplay.Command.HIDE -> leave()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        wifiLock?.release()
        super.onDestroy()
    }

    private fun open() {
        turnScreenOn()
        if (screen.isInFront) return
        if (!screen.canOpen.value) log.w { "The TV does not let the app open by itself" }
        openedByServer = true
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Goes back to what was on the TV before, unless the music plays on the TV itself. */
    private fun leave() {
        val playsHere = display.picture.value?.let { it.heardHere && it.player.player.isPlaying } == true
        if (openedByServer && !playsHere) screen.leave()
        openedByServer = false
    }

    private fun turnScreenOn() {
        // The only way to wake a TV from a service. The activity then keeps the screen on.
        @Suppress("DEPRECATION")
        val flags = PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP
        getSystemService(PowerManager::class.java).newWakeLock(flags, "MusicAssistant:open").acquire(WAKE_MS)
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.tv_display_service), NotificationManager.IMPORTANCE_MIN),
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.tv_display)
            .setContentTitle(getString(R.string.tv_display_service))
            .build()
    }

    companion object {
        private val log = Logger.withTag("TvDisplayService")
        private const val CHANNEL = "tv_display"
        private const val NOTIFICATION_ID = 7301
        private const val WAKE_MS = 10_000L

        fun start(context: Context) {
            context.startForegroundService(Intent(context, TvDisplayService::class.java))
        }
    }
}

/** Brings the display back after a restart of the TV and after an update of the app. */
class TvBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) {
            TvDisplayService.start(context)
        }
    }
}
