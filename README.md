# Semicircle

A private period tracker for one person, for Android. Everything she logs stays in a database on
her phone. There is no account and no server. The app only goes online to look for its own updates
on GitHub.

## Updating her phone

Push to GitHub, and the rest happens by itself:

| Push to | What GitHub Actions builds | Who sees it |
| --- | --- | --- |
| `main` | A stable release, such as `v1.1.0-202612281200` | Her phone offers it on Home when she opens the app |
| `develop` | A test build, such as `v1.1.0-dev.202612281130` | Only someone who taps **Check for updates** in Settings |

She taps **Update**, then Android asks her to confirm. Her data stays. The commit message is shown to
her as what's new, so write it for her. To raise the version number, edit `baseVersion` in
`app/build.gradle.kts`.

### One-time setup

1. Create a **public** GitHub repository. The app reads its releases without signing in, so a private
   one won't work. Anyone can then read the code and download the app, but not her data.
2. Put its name in `gradle.properties`, as `ptracker.updateRepo=owner/repo`.
3. Run `backup_signing_key.bat`. It saves the signing key and tells you which secret to add on GitHub.
4. Push to `main`, and check that a release with an APK appears on the repository's Releases page.
5. Run `distribute.bat` once. The app on her phone today only looks for updates on Firebase, so this
   sends her one last update that way. After she installs it, her app looks on GitHub.

Do step 4 before step 5. Her phone then gets the newest build, with nothing left to install.

The first time she updates from GitHub, Android asks her to allow Semicircle to install apps.

## The signing key

Android only installs an update signed with the same key as the app already on the phone. Her app is
signed with the Android debug key from Arnav's PC (`.android\debug.keystore` in the user folder).
**If that key is lost, she would have to uninstall the app, which deletes her data.**

Keep two copies of the `.ptracker-keys` folder that `backup_signing_key.bat` makes, and never commit
it. The build script and GitHub Actions both refuse an APK signed with any other key. To build on
another PC, copy the folder into your user folder there.

If her app ever refuses an update, don't uninstall it. Export her data from Settings first.

## Building on the PC

Run `build_apk.bat`. It runs the tests, builds a signed APK into `dist`, and installs it if a phone is
connected over USB with debugging on. It needs Android Studio, which brings the Android SDK, and
Java 17.

To run only the tests: `gradlew.bat testDebugUnitTest`

## Where things are

Kotlin, Jetpack Compose (Material 3), Room, DataStore and WorkManager. Android 8.0 or newer.

| Folder in `app/src/main/java/com/arnav/periodtracker` | What it holds |
| --- | --- |
| `data` | The database, settings, predictions, logging rules, export and import |
| `notifications` | Reminders |
| `ui` | Screens, components and theme |
| `updates` | Finding, downloading and installing new versions |
| `viewmodel` | What connects the screens to the data |

## Good to know

- The app used to be called P-Tracker. The app id `com.arnav.periodtracker`, the settings file
  `ptracker_settings`, the `.ptracker-keys` folder, the `PTRACKER_KEYSTORE_BASE64` secret and the
  `ptracker.*` build settings keep the old name on purpose. Changing the first two would lose her data.
- Google account backup is off. Her history can still be copied during the setup of a new phone, and
  **Export** in Settings saves a file that **Import** reads back.
- Predictions are estimates from averages. They aren't medical advice or contraception.
