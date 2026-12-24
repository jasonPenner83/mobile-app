# Music Assistant TV

The `tv` build type is the phone app for Android TV, with the play screen and the visualizer of the car
build. It installs next to every other build (`io.music_assistant.client.tv`) and has its own sign-in. It is
for this fork only. The play screen itself is in `docs/FULL-SCREEN-CAR.md`.

- `TvApplication` binds `PlayScreenHost` with `onTv`. The first start turns the built-in player on, because
  the visualizer hears only that player. For another player, the loudness of the track moves the picture.
- `RemoteControl` (`ui/compose/home/players/playscreen/`) takes the keys of the remote in the play screen.
  The buttons hide after 6 s of music, and the next press only shows them. The media keys work at all times.
  The focus starts on Play and stays in the play screen. Back closes it.
- The play screen opens by itself after 15 s without a key while music plays, and it keeps the TV awake.
- `ProvideRemoteFocus` makes the focused item stronger in the whole app. The other screens are the screens of
  the phone, so some of them need more presses than a real TV app.
- The side bar has no edit mode, because the focus starts at its top and the first press would open it.
- Sign in with a user name and a password, or with a token. A TV has no browser for the other ways.
- The APK holds 64-bit and 32-bit code, because the small SHIELD runs 32-bit apps only.

Build: `./gradlew :androidApp:assembleTv -PtvBuild=<number>`. The "TV APK" workflow builds, tests and publishes
each push to the `ma-tv-latest` release. There is no in-app updater: install the new APK over the old one.
