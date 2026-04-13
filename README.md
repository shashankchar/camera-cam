# Camera Cam

Camera Cam is an Open Camera / Almalence-based Android camera fork with experimental professional 3D LUT support for cinematic preview and output workflows.

## Features

- Standard `.cube` 3D LUT parsing with `TITLE`, `LUT_3D_SIZE`, `DOMAIN_MIN`, `DOMAIN_MAX`, comments, and RGB data support.
- Built-in neutral Rec.709-style identity LUT fallback.
- LUT import and persistence through app storage.
- GLES 3.0 preview LUT shader using 3D texture sampling.
- Minimal LUT preview UI, selector, and current LUT overlay.
- Optional LUT baking for JPEG photo output.
- LUT baking hook for the existing GPU video path.
- Safer startup behavior when legacy native libraries are unavailable.

## Current Limitations

- Standard non-GPU `MediaRecorder` video recording is not fully LUT-baked yet.
- Some legacy native features from the original Almalence codebase may be disabled if native `.so` libraries are not packaged.
- This branch is debug-build oriented and is not Play Store release-ready.

## Build Debug APK

Use Android Studio JBR and the included Gradle wrapper:

```powershell
cd "C:\Users\LENOVO\Desktop\open cam\OpenCamera"
$env:GRADLE_USER_HOME="C:\Users\LENOVO\Desktop\open cam\OpenCamera\.gradle-user"
$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :app:assembleDebug
```

Generated APK:

```text
app\build\outputs\apk\debug\app-debug.apk
```

## Install On Phone

With USB debugging enabled:

```powershell
"C:\Users\LENOVO\AppData\Local\Android\Sdk\platform-tools\adb.exe" install -r "C:\Users\LENOVO\Desktop\open cam\OpenCamera\app\build\outputs\apk\debug\app-debug.apk"
```

Or copy the APK to the phone and open it from a file manager.

## LUT Usage

1. Open the camera app.
2. Enable Camera2 mode if needed.
3. Open LUT settings or the LUT UI control.
4. Import a `.cube` LUT.
5. Select `None`, the built-in neutral LUT, or an imported LUT.
6. Use preview-only mode for clean recordings, or enable bake mode for supported photo/GPU video output paths.

## Validation

Verified locally:

```text
.\gradlew.bat :app:assembleDebug
```

The debug APK was also installed and launched on a connected Android phone through ADB.
