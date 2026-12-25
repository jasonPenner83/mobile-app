# Music Assistant TV

The `tv` build type turns an Android TV into a speaker and a display of Music Assistant. It has no library: a user
starts the music from any other client, and the TV shows the play screen of the car build
(`docs/FULL-SCREEN-CAR.md`) with the visualizer. It installs next to every other build
(`io.music_assistant.client.tv`), has its own sign-in, and is for this fork only.

## What shows on the TV

- **Speaker**: the built-in player is on, with the name "<device> Display". The server hides the player of an app
  by default, so the TV lists it once for all users and in Home Assistant (`hide_in_ui`). A user can hide it again.
  This needs a user with `config.players.write`.
- **Display**: the TV registers with `dashboard/register` (server 2.11). The web frontend then offers it under
  "Show dashboard" of each player. `dashboard_show` puts that player on the TV, and `dashboard_hide` ends it.
- The music that plays on the TV itself goes before the player that a user sent. See `pictureOf` in `TvDisplay`
  (`data/display/`), which owns all of this. Without either, `TvDisplayScreen` tells how to send something.

## Coming up by itself

`TvDisplayService` keeps the connection while another app is open, and `TvBootReceiver` starts it after a restart of
the TV. A dashboard, or music that starts on the TV after 10 s of silence, wakes the screen and opens the app. The end
of a dashboard goes back to the app before. Android 10 and newer let a background app open only with "Display over
other apps", so the waiting screen asks for it. If a TV has no page for it:
`adb shell appops set io.music_assistant.client.tv SYSTEM_ALERT_WINDOW allow`.

## The sound of the visualizer

- The TV itself plays: the samples of the built-in player.
- Another player: `ServerSpectrum` gets the samples from the "MilkDrop Visualizer" plugin of the server
  (`/milkdrop_visualizer`), on a direct connection only. Without the plugin, the loudness of the track moves the picture.

## Remote

- `RemoteControl` hides the buttons after 6 s of music, and the next press only shows them. The media keys work at
  all times. The focus starts on Play. The top row has the list of visualizers. Back leaves the app,
  and the music and the connection go on. There is no way to the settings, because a remote cannot move in them.
- `ProvideRemoteFocus` makes the focused item stronger in the whole app.
- Sign in with a user name and a password, or with a token. A TV has no browser for the other ways.
- The APK holds 64-bit and 32-bit code, because the small SHIELD runs 32-bit apps only.

Build: `./gradlew :androidApp:assembleTv -PtvBuild=<number>`. The "TV APK" workflow builds, tests and publishes
each push to the `ma-tv-latest` release. There is no in-app updater: install the new APK over the old one.
