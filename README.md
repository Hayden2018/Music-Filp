# Music Flip

An experimental Android application for hands-free PDF sheet-music page turning using front-camera facial gesture detection. Built with Java, Android Studio, and Google MediaPipe Face Mesh.

## Key Features

- **Hands-free page turning** via Google MediaPipe Face Mesh (`0.9.3.0`) + a custom 3D face-alignment & linear-SVM detector (`SVMDetector` + `res/raw/blink_params.json`):
  - **Winking (Left / Right):** Flip to the previous or next page.
  - **Nodding:** Flip to the next page (with head-shake rejection to reduce false triggers).
- **PDF Sheet Library & Viewer:** Import PDF scores via the Android file picker or "Open with Music Flip", rename/delete saved scores, swipe manually, keep screen awake while reading, and toggle page-flip sound effects.
- **Customization:** Adjustable wink/nod sensitivity, Light/Dark/System theme, English & Traditional Chinese (`zh-rTW`), and optional daily practice reminder notifications.

## Build & Install Debug APK

### Prerequisites
- **Android Studio** (or Android SDK with Platform 34 & Build-Tools `34.0.0`)
- **JDK 21**
- Configure `local.properties` in the project root with your Android SDK path:
  ```properties
  sdk.dir=C\:\\Path\\To\\Android\\Sdk
  ```

### Build via Gradle (Terminal)
```powershell
# Windows
.\gradlew.bat assembleDebug

# macOS / Linux
./gradlew assembleDebug
```

The installable debug APK is generated at:
```text
MusicFlip/build/outputs/apk/debug/MusicFlip-debug.apk
```

### Sideload to an Android Device
Enable USB Debugging on your device and run:
```powershell
adb install -r MusicFlip/build/outputs/apk/debug/MusicFlip-debug.apk
```
*(Or copy `MusicFlip-debug.apk` directly to your device and install it manually.)*
