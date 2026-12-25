package io.music_assistant.client.tv

import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import io.music_assistant.client.MyApplication
import io.music_assistant.client.data.MainDataSource
import io.music_assistant.client.data.display.TvDisplay
import io.music_assistant.client.data.display.TvOpener
import io.music_assistant.client.di.playScreenModule
import io.music_assistant.client.settings.SettingsRepository
import io.music_assistant.client.utils.mainDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
import org.koin.android.ext.android.get
import org.koin.dsl.bind
import org.koin.dsl.module
import java.util.UUID

/** Music Assistant TV: a display and a speaker of the server. See `docs/ANDROID-TV.md`. */
class TvApplication : MyApplication() {
    private val setup: SharedPreferences by lazy { getSharedPreferences(SETUP, MODE_PRIVATE) }

    override val extraModules = arrayOf(
        playScreenModule(onTv = true),
        module {
            single { TvScreen(this@TvApplication) } bind TvOpener::class
            single {
                val dataSource = get<MainDataSource>()
                TvDisplay(
                    id = displayId(),
                    apiClient = get(),
                    settings = get(),
                    players = dataSource.playersData.map { it.dataOrNull.orEmpty() },
                    localPlayer = dataSource.localPlayer,
                    grantedScopes = dataSource.grantedScopes,
                    listing = ListedPlayers(setup),
                    scope = CoroutineScope(SupervisorJob() + mainDispatcher),
                )
            }
        },
    )

    override fun onCreate() {
        super.onCreate()
        setUpPlayer()
        registerActivityLifecycleCallbacks(get<TvScreen>())
        // The process can start without the activity, after a restart of the TV.
        get<TvDisplay>()
    }

    /** The built-in player is on, and the server sets its volume like the volume of any speaker. */
    private fun setUpPlayer() {
        if (setup.getInt(SETUP_VERSION, 0) >= CURRENT_SETUP) return
        get<SettingsRepository>().apply {
            val device = Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME) ?: Build.MODEL
            // The Google Cast player of the TV already has the name of the device.
            setSendspinPlayerSettings(
                sendspinPlayerSettings.value.copy(name = "$device Display", serverVolume = true),
            )
            setSendspinEnabled(true)
        }
        setup.edit().putInt(SETUP_VERSION, CURRENT_SETUP).apply()
    }

    private fun displayId(): String = setup.getString(DISPLAY_ID, null)
        ?: "tv_${UUID.randomUUID()}".also { setup.edit().putString(DISPLAY_ID, it).apply() }

    private class ListedPlayers(private val setup: SharedPreferences) : TvDisplay.Listing {
        override fun isDone(key: String) = setup.getBoolean("$LISTED$key", false)
        override fun setDone(key: String) = setup.edit().putBoolean("$LISTED$key", true).apply()
    }

    private companion object {
        const val SETUP = "tv_setup"
        const val SETUP_VERSION = "version"
        const val CURRENT_SETUP = 2
        const val DISPLAY_ID = "display_id"
        const val LISTED = "listed/"
    }
}
