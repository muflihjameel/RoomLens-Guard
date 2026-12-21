# RoomLens Guard — Native Android

A native Android room-inspection assistant, built with Java, AndroidX CameraX, Android's magnetic field sensor API, and native Android views. It is not a website wrapper. Android 8.0+ (API 26), target API 35. Designed with a phone such as Samsung Galaxy M34 in mind.

## Build the installable APK on GitHub

1. Create an **empty private repository** at https://github.com/new with a name such as `roomlens-guard`. Leave the README, license and .gitignore options unchecked.
2. Extract this ZIP. Open the extracted `RoomLens-Android` folder in File Explorer, then open a terminal in that folder. You should see the `app`, `.github`, `settings.gradle` and `build.gradle` entries.
3. If using Git on your computer, run these commands in the extracted folder. Replace the example account and repository name with the repository URL GitHub gives you.

   ```sh
   git init -b main
   git add .
   git commit -m "Add native RoomLens Guard Android app"
   git remote add origin https://github.com/YOUR_USERNAME/roomlens-guard.git
   git push -u origin main
   ```

   Use GitHub's normal sign-in / Git Credential Manager if prompted. Do not put a password or access token in source files.

   Alternatively upload the extracted project's contents through GitHub (not the ZIP itself). Check that `.github/workflows/build-apk.yml` exists at the repository root; it must be uploaded too. For web uploads that omit the hidden directory, create that file with its exact path and copy the workflow contents into it.

4. Open the repository's **Actions** tab. A workflow called **Build RoomLens Android APK** will run after the push to main/master. If it doesn't start, select that workflow and use **Run workflow**.
5. When the workflow is successful, open its run summary and download the **RoomLens-Guard-APK** artifact. GitHub packages the artifact in a ZIP; extract it to obtain `RoomLens-Guard.apk`.
6. Transfer the APK to your phone, open it, and use Android's normal per-app permission dialog to allow installation from the source you trust. Install only the APK you built in your own GitHub repository. The APK is debug-signed by Android's build tools, not distributed through the Play Store.

GitHub Actions installs Java 17, Gradle 8.11.1, Android SDK 35, runs detector unit tests, builds an installable debug APK, verifies its APK signature and uploads it as an artifact. No Android Studio or local SDK is required for that workflow. The project intentionally does not contain a Gradle wrapper binary; the workflow installs Gradle directly.

Debug signing keys may differ between separate GitHub runners. Future builds can require a persistent signing key to install as updates without deleting app data. Do not uninstall an existing app until you have exported any reports you wish to retain.

## What it does

- **Lens Reflection:** native rear/front camera preview, flashlight where supported, tap to focus, zoom, adjustable sensitivity, and amber rings around small, high-contrast visible light points detected in multiple frames.
- **Night / IR aid:** highlights bright white and violet-ish points in ordinary camera RGB frames. Some cameras filter near-infrared. Test visibility using a remote control, and consider switching between front and rear cameras. This is not an IR sensor or a specialist optical lens detector.
- **Visual sweep:** manual camera inspection without automatic highlighting.
- **Magnetic:** actual magnetometer measurements (µT) if hardware is present, optional user-selected baseline and peak field change. A magnetometer is not an RF detector. Magnets, speakers, wiring, metal and the phone case may affect it. Never treat field changes as a camera classification.
- **Review:** 8-area checklist, up to 20 manually flagged observations, opt-in photo snapshot, local storage and a self-contained HTML inspection report that can be saved through Android's file picker.

Everything is processed locally. The Android manifest requests CAMERA only; it does not request INTERNET, contacts, microphone, network scans or location. Photos and checklists are stored in private app storage, are not automatically uploaded, and are excluded from Android cloud backup. Exporting a report is an explicit user action. Camera and sensor use stop when the app is backgrounded or when the relevant tab is left.

## Safety and accuracy

The algorithm is an unvalidated visible-light heuristic. It does not detect or identify a hidden camera itself. Ordinary reflections, LEDs and shiny surfaces can produce highlights; hidden, powered-off, non-reflective, or obstructed cameras may not produce any. No negative result means that the room is camera-free. A magnetometer cannot certify a camera either. There is no Wi-Fi, Bluetooth, or RF scanning in this version. Do not tamper with suspected devices or electrical fixtures. Leave the private area and contact hotel management or local authorities if you suspect surveillance.

## Build and verification status

The dependency-free Java detector was tested locally on synthetic images for white glints, night-mode violet points, large lights, uniform scenes, visual mode, and temporal tracking. Android Java syntax, manifest and workflow syntax were checked. The Android SDK and GitHub credentials were unavailable in the authoring workspace, so no full Android compilation, emulator run, or physical-phone camera test was performed here. The first workflow build is the necessary integration test.

### Phone acceptance test

- Launch the app. Test denied and granted camera permissions.
- Start the rear-camera scan. Check preview, stop, flashlight, focus, and zoom.
- Try a normal reflective object at a safe angle; confirm that highlights are clues only.
- Switch camera; test visual and night modes without the torch.
- Check whether a TV remote emits a visible dot in the phone preview; if not, the camera may filter IR.
- Start the magnetic sensor, set a baseline, then observe a nearby ordinary magnetic object without making a camera claim.
- Flag an observation, save an optional camera image, complete checklist items, reopen the app, and export a report. Confirm that the report is legible and any included photo is present.
- Verify that backgrounding the app stops the camera and sensor; ensure the camera permission indicator turns off.

### Local detector test (optional)

With a JDK installed:
```sh
mkdir -p test-classes
javac -d test-classes app/src/main/java/com/roomlens/guard/PointDetector.java tests/DetectorSelfTest.java
java -cp test-classes com.roomlens.guard.DetectorSelfTest
```
