# GHOST-01

A black-and-white, terminal-style Android app that shows your camera, microphone, Wi-Fi,
Bluetooth and location state, helps you switch radios off, and restores them later.
Android 8.0 or newer.

> This is source code. It has **not yet been compiled or tested on a phone**.
> Build it with one of the methods below. If the build fails, copy the error text and send it back.

## 1. How to get the APK

### A. Online with GitHub (no Android Studio)
1. Unzip `GHOST-01.zip`.
2. Create a free account at github.com and a new repository.
3. Upload everything **inside** the `GHOST-01` folder, keeping the folder structure
   (a computer browser with drag and drop is easiest).
4. Check that `.github/workflows/build.yml` is there. Hidden folders are often skipped.
   If it is missing: **Add file > Create new file**, type that exact path as the name,
   paste the file's contents, and commit.
5. Open the **Actions** tab, then **Build APK**. It runs after each upload, or press **Run workflow**.
6. When it shows a green tick, open the run and download **GHOST-01-apk** under *Artifacts*.
7. Unzip it to get `app-debug.apk`.

### B. Android Studio (computer)
1. Install Android Studio and choose **Open**, then select the `GHOST-01` folder.
2. Wait for Gradle sync (internet needed the first time). Accept any SDK 35 download.
3. **Build > Build APK(s)** (menu names vary a little between versions).
4. The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

### C. Command line
Needs JDK 17 and the Android SDK (`ANDROID_HOME` set).

    sh gradlew assembleDebug        # Windows: gradlew.bat assembleDebug

## 2. Install on your phone
Copy the APK to the phone, open it, and allow **Install unknown apps** for the file manager
or browser you used. This is a debug build for personal use, not a Play Store release.
A later build from another computer may be signed differently; if Android refuses to
update, uninstall the old one first. Press RESTORE before uninstalling, or the saved
snapshot is lost.

## 3. How it works

| Button | What happens |
|---|---|
| ACTIVATE | Reads state, saves a snapshot, then handles each enabled radio one at a time, verifying each |
| RESTORE | Loads the snapshot, compares, changes only what differs, verifies |
| CONTROLS | Toggles one radio, or opens privacy settings |
| CLEAR | Empties the terminal view only; LOGS keeps the history |
| PAUSE | Freezes the terminal; events are still recorded |

**When a settings screen opens, change the switch yourself, then return to GHOST-01.**
It reads the state again and reports OK or `!!` (failed). Android decides what apps may do:

| Item | What the app can do |
|---|---|
| Wi-Fi | Switches it itself on Android 8-9; on 10+ opens the Wi-Fi panel |
| Bluetooth | Tries itself on Android 8-12; on 13+ opens settings |
| Location | Opens settings on all versions |
| Camera, microphone | Shows AVAILABLE / IN USE. Cannot switch off. Android 12+ phones may offer Quick Settings toggles |

The camera/mic switches are not read, saved or restored by the app. AVAILABLE does not
mean a privacy toggle is on or off.

**MODE:** STANDBY (nothing saved), ACTIVATING / RESTORING / WORKING,
ACTIVE (snapshot saved, all three radios not reading as enabled), PARTIAL (snapshot saved, something still on).

**"Anonymous"** describes the style only. The app does not hide your identity, IP address
or phone number, and mobile data and calls keep working. Use airplane mode to cut those.
It has no internet permission, so it sends nothing anywhere. No root, no shell commands.

## 4. Where the files are

| File | Purpose |
|---|---|
| `app/src/main/java/com/ghost01/MainActivity.java` | Screens, terminal, navigation |
| `.../ControlManager.java` | ACTIVATE, RESTORE, step queue |
| `.../DeviceManager.java` | Reads device state |
| `.../PrivacyManager.java` | Decides what can be controlled directly |
| `.../SnapshotManager.java` | Saves the original settings |
| `.../VerificationManager.java` | Checks the result |
| `.../Log.java` | Logging system behind the terminal (last 3000 lines) |
| `.../Target.java` | List of controlled radios |
| `app/src/main/AndroidManifest.xml` | Permissions |
| `app/src/main/res/drawable/ic_ghost.xml` | Icon artwork |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | Adaptive and themed icon |
| `app/src/main/res/values/styles.xml` | Black theme |
| `.github/workflows/build.yml` | Online APK build |

On the phone, the log and snapshot are in the app's private storage.

## 5. First test
1. Turn Wi-Fi, Bluetooth and location on, then open the app and check the states match.
2. Press ACTIVATE and switch each off when asked.
3. Press RESTORE and switch them back.
4. Try once leaving a switch unchanged: the terminal should report a failure.
