package io.music_assistant.client.tv

import android.os.Build
import android.provider.Settings
import io.music_assistant.client.MyApplication
import io.music_assistant.client.di.playScreenModule
import io.music_assistant.client.settings.SettingsRepository
import org.koin.android.ext.android.get

/** The normal app with the play screen, for a TV and its remote. */
class TvApplication : MyApplication() {
    override val extraModules = arrayOf(playScreenModule(onTv = true))

    override fun onCreate() {
        super.onCreate()
        val setup = getSharedPreferences(SETUP, MODE_PRIVATE)
        if (setup.getBoolean(SETUP_DONE, false)) return
        // The visualizer hears only the built-in player, so a new install has it on.
        get<SettingsRepository>().apply {
            val device = Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME) ?: Build.MODEL
            setSendspinPlayerSettings(sendspinPlayerSettings.value.copy(name = "$device TV app"))
            setSendspinEnabled(true)
        }
        setup.edit().putBoolean(SETUP_DONE, true).apply()
    }

    private companion object {
        const val SETUP = "tv_setup"
        const val SETUP_DONE = "done"
    }
}
