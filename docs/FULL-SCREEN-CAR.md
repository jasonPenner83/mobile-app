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
- `FullScreenUpdater` compares the version code with `version.txt` of the `ma-fullscreen-latest` release
  and installs the APK through Shizuku.

Build: `./gradlew :androidApp:assembleFullScreen -PfullScreenBuild=<number>`. The "Full Screen APK"
workflow builds, tests and publishes each push.
