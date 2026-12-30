# PS4 PKG Turbo

High-speed Android app (Kotlin + Jetpack Compose) to transfer `.pkg` files from your phone to a PS4 over local Wi-Fi or mobile hotspot — no internet required.

## Features

- **High-Speed HTTP/1.1 Server:** Tuned for large 20–50+ GB PKG files with `TCP_NODELAY`, large socket send buffers, configurable streaming buffer (`128 KB` – `1 MB`), and full HTTP `Range` (`206 Partial Content`) + `HEAD` support.
- **PS4 Remote Package Installer (RPI) Mode:**
  - Auto-scan local network for PS4 running RPI on port `12800`
  - Send single or batch PKG queue (`game + update + DLC`) directly via `/api/install`
  - Live upload speed (`MB/s`), peak speed, ETA, and PS4 task progress polling
  - Pause, Resume, and Stop active RPI tasks from your phone
- **Direct HTTP Link Mode:**
  - Built-in dark web portal at `http://<PHONE_IP>:<PORT>/`
  - QR code, Copy URL, Share Links, and JSON API (`/api/files`)
  - Works with PS4 Browser, PS4-Xplorer, or PC DirectPackageInstaller
- **Background Reliability:** Foreground `dataSync` service with `PARTIAL_WAKE_LOCK` and high-performance Wi-Fi Lock so transfers keep running when the screen turns off.
- **PKG Header Inspector:** Validates PS4 `\x7FCNT` magic bytes and extracts Content ID / Title ID automatically.

## How to Get the APK

1. Open the **Actions** tab of this GitHub repository.
2. Click the latest green **Build Android APK** workflow run.
3. Under **Artifacts**, download **PS4-PKG-Turbo-APK** and unzip it to get `PS4-PKG-Turbo-debug.apk`.
4. Install it on your Android phone (Android 7.0+).

## Max Transfer Speed Tips

1. Connect your **PS4 to the router with an Ethernet (LAN) cable** for 3x–5x faster speeds.
2. Connect your **phone to 5 GHz Wi-Fi** (2.4 GHz is limited to ~5–8 MB/s).
3. No router? Turn on your **phone's 5 GHz Hotspot** and connect your PS4 to it (works offline with zero mobile data).
4. Set **Battery Optimization** for *PS4 PKG Turbo* to **Unrestricted** in Android settings so large transfers are never killed.
5. Keep **Remote Package Installer** open on your PS4 while sending.

## Local Build

```bash
./gradlew testDebugUnitTest assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`
