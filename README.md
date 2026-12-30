# Glade

Material You launcher. [Download Glade 1.0 for Android (debug APK)](https://raw.githubusercontent.com/ermolajkinv-creator/Glade/eec6c6fe1b412a3edfd5b8fb4ae3249e61c2dcab/Glade-debug.apk) for testing.

A Kotlin and Jetpack Compose home app for Android 8.0 and newer. Android 12 and newer use the system dynamic color palette. Older devices use light and dark green palettes.

## Build and install

Use JDK 17, Android SDK Platform 35, Build Tools 35.0.0 and Platform Tools. Open the project in Android Studio or set ANDROID_HOME and run the following from the project directory.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open Glade from your existing launcher to try it. To make it your home screen, choose **Settings → Apps → Default apps → Home app → Glade**. Choose your previous launcher in the same menu to switch back. Menu names vary by device.

## Controls

- Swipe up or tap the arrow to see apps. Search by any part of the name.
- Tap an empty dock slot to fill it. Long-press a favorite to replace or remove it. Choosing an existing favorite moves it to the selected slot.
- Long-press a drawer app for App Info or Uninstall. Android handles confirmation and may prevent removal of protected apps.

## Scope and distribution

The app queries MAIN/LAUNCHER activities for the current Android user, excluding Glade itself. It preserves separate launchable activities within one package. Work profiles and private spaces are outside this implementation. Dock choices are local component identifiers. The app has no network permission. It requests QUERY_ALL_PACKAGES for broad visibility and REQUEST_DELETE_PACKAGES for system-mediated removal. The manifest scopes a lint exception for QueryAllPackagesPermission to that declaration. Before Play distribution, review restricted-permission eligibility and declaration requirements. Consider scoped package visibility if broad access is unnecessary.

Build a release APK or bundle with your own signing key for distribution. The debug build is for testing.

## Device checks before release

1. On API 26–30 and 31+, check wallpaper visibility, day/night contrast, date rollover, battery updates, rotation, large fonts and system navigation insets.
2. Open the drawer from blank space and over the dock. Check scrolling, keyboard dismissal, Back and Home. Launch two activities from the same package.
3. Move and remove favorites, restart the process and confirm the saved order. Install, update and remove a test app while Glade is active. Verify cancellation of uninstall leaves the app available.
4. Profile drawer scrolling and app refresh on a low-memory device with a large app library.

## License

Glade is free software distributed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). It comes without warranty. The Gradle wrapper and third-party dependencies retain their respective licenses.
