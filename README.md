# Data Manager

A personal Android app to manage a phone hotspot and mobile data: live speed,
hotspot usage, connected devices, a Wi-Fi QR code, and **Sleep mode**, which turns
off the hotspot and mobile data automatically (at a time, when your devices
disconnect, when idle, on low battery or at a data cap).

Built for Android 10 without root (target phone: Infinix Hot 10).

## Install

1. On your phone, open the [latest release](https://github.com/musman7888/data-manager/releases/latest).
2. Download the `.apk` and open it. Allow "Install unknown apps" for your browser when asked.

Every push to `main` builds a new APK automatically (GitHub Actions) and publishes it as a release.

## Start the helper (after every phone restart)

Android doesn't let normal apps turn the hotspot or mobile data off, list hotspot
devices or change the hotspot password. The app includes a small **helper** that
runs with ADB (developer) access. Start it from a PC:

1. Phone: Settings → About phone → tap **Build number** 7 times, then
   Developer options → turn on **USB debugging** (once).
2. PC: download [SDK Platform-Tools for Windows](https://developer.android.com/tools/releases/platform-tools) and unzip it (once).
3. Connect the phone with USB and allow USB debugging.
4. In the platform-tools folder, open `cmd` and run:

   ```
   adb shell sh /sdcard/Android/data/com.usman.datamanager/files/start.sh
   ```

5. When it says the helper is running, unplug. It keeps working until the phone restarts.

Open the app once before running the command (it writes `start.sh` on launch).

## Features

| Feature | Needs helper |
|---|---|
| Live speed gauge, speed test | No |
| Hotspot usage (today / session / week / month, charts) | Yes |
| Connected devices, names, trusted devices, new-device alerts | Yes |
| Sleep mode: time, device disconnect, idle, battery, data cap rules | Yes |
| QR code and sharing from saved details | No |
| Read or change hotspot name/password on the phone | Yes |
| Remove unknown devices (new password + hotspot restart) | Yes |
| Quick Settings tile for Sleep mode | No |

Not possible without root: data per device and per-device speed limits.

## Project

- Kotlin + Jetpack Compose, Material 3, single activity
- `helper/HelperMain.kt`: the ADB-level helper (`app_process`), localhost socket, token + uid check
- `service/Services.kt`: foreground monitor, Sleep mode rules, tile, boot reminder
- `ui/`: screens and animated components

The release APK is signed with a key stored only in GitHub Actions secrets.
