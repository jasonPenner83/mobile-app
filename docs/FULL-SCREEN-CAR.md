# Music Assistant Full Screen

The `fullScreen` build type is the phone app as an Android Auto parked app. It installs next to the
normal app (`io.music_assistant.client.fullscreen`) and has its own sign-in. It is for this fork only.

- Android Auto lists a sideloaded parked app if it has `CAR_LAUNCHER` and `appCategory="video"`, if its
  installer record is the Play Store, and if it does not declare a car app. So
  `androidApp/src/fullScreen/AndroidManifest.xml` removes the Android Auto media service. The normal app
  keeps it.
- `CarScreenMode` works on the car display only: it hides the system bars, opens the keyboard, and covers
  the app while the truck moves. The speed comes from aa-proxy-rs (`http://10.0.0.1/speed`). No reading
  means parked.
- `CarKeyboard` is a copy of the file in NuvioPlusIPTV-Mobile. It sends key events to the main window, so
  it does not type into dialogs, such as "Create playlist".
- The car screen has no floating buttons. The keyboard opens when a text field gets the focus, and the
  update button shows on the phone only.
- `PlayScreen` (`composeApp`, `ui/compose/home/players/playscreen/`) takes the place of the expanded player on
  the car display. It also opens by itself after 15 s without a touch while music plays. The queue button
  shows the queue at full width with the small player of the main page (`queueOnly` in `PlayersPager`). A tap on the artwork shows the next visualizer (`VisualizerStyle`), and the visualizer button lists all of them (`VisualizerPicker`), with a choice for a new one each song. The list closes by itself.
- The side bar shows icons only (`IconRail` in `nav`), to give the space to the content. It has no edit
  mode. Edit the side bar on the phone.
- The visualizer shows the real sound of the built-in player: `SpectrumTapSink` keeps the last samples that
  go to the `AudioTrack` and reads them at the playback position. The delay of Android Auto after the
  `AudioTrack` is unknown, so it is not corrected. For another player, the loudness of the track
  (`audio_analysis/wave_form`) moves a made-up spectrum.
- `FullScreenUpdater` compares the version code with `version.txt` of the `ma-fullscreen-latest` release
  and installs the APK through Shizuku.

Build: `./gradlew :androidApp:assembleFullScreen -PfullScreenBuild=<number>`. The "Full Screen APK"
workflow builds, tests and publishes each push.
