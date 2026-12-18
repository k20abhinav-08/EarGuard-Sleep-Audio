# EarGuard — Smart Sleep Audio Protection

**EarGuard** is a lightweight, offline Kotlin Android utility app designed to stop your music or podcasts when you fall asleep with earphones in.

Unlike standard sleep timers that stop playback after a fixed countdown no matter what you are doing, EarGuard only intervenes when **three conditions are true at the same time**:

1. **Earphones are connected** (wired, USB, or Bluetooth/TWS)
2. **Media audio is actively playing** (works across apps, including music players and browsers)
3. **The phone screen is off**

When all three conditions match at the scheduled check interval, EarGuard wakes the screen, ducks the media volume, speaks a quick in-ear voice check-in using Android `TextToSpeech`, and shows a lock-screen notification with an **"I am awake"** button. If you don't respond (or unlock your phone) within the grace period, it pauses playback automatically and shuts itself down shortly after to save battery.

---

## Features

- **Triple-condition sleep detection:** Checks `AudioManager.getDevices(...)`, `AudioManager.isMusicActive`, and `!powerManager.isInteractive`.
- **Wired & Bluetooth support:** Detects `TYPE_WIRED_HEADSET`, `TYPE_WIRED_HEADPHONES`, `TYPE_USB_HEADSET`, `TYPE_BLUETOOTH_A2DP`, and `TYPE_BLUETOOTH_SCO`.
- **Reliable background scheduling:** Uses `AlarmManager.setExactAndAllowWhileIdle` (with `SecurityException` fallback to `setAndAllowWhileIdle`) so checks fire reliably even when the screen is off.
- **In-ear voice check-in with audio ducking:** Temporarily requests `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` and prompts via `TextToSpeech` before pausing.
- **Two-stage grace period & auto-shutdown:**
  - **20-second** grace period to tap **"I am awake"** on the lock screen (or unlock the phone) before media is paused via `KEYCODE_MEDIA_PAUSE`.
  - **2-minute** post-pause window to restart the timer; otherwise, the foreground service stops itself automatically.
- **Selectable check intervals:** Choose **5**, **8**, or **13 minutes** (persisted via `SharedPreferences`). The selector locks while monitoring is active and unlocks automatically when stopped or auto-shutdown completes.
- **Live UI state sync:** `EarGuardService` broadcasts `ACTION_EARGUARD_STATE_CHANGED` so `MainActivity` stays in sync with background state changes.
- **Midnight Aurora dark UI:** Programmatic dark-mode UI built directly in Kotlin (`MainActivity.kt`) with status pill, start/stop controls, battery optimization shortcut, and bottom timer dock.
- **Privacy-first & offline:** Requests **no `INTERNET` permission** — zero tracking, zero analytics, zero ads.

---

## How It Works

```text
Start EarGuard (5 / 8 / 13 min)
        │
        ▼
AlarmManager schedules next check (ELAPSED_REALTIME_WAKEUP)
        │
        ▼
Check: Earphones connected AND media playing AND screen off?
   ├── No  ──► Reschedule next check
   └── Yes ──► Wake screen + duck audio + TTS voice alert + lock-screen notification
                  │
                  ├── User taps "I am awake" OR unlocks phone ──► Reset timer
                  └── No response within 20s ──► Dispatch KEYCODE_MEDIA_PAUSE
                                                      │
                                                      ├── User taps "I am awake" within 2 min ──► Restart timer
                                                      └── No response ──► Auto-shutdown service
```

---

## Project Structure

```text
EarGuard/
├── androidApp/
│   └── src/main/
│       ├── AndroidManifest.xml
│       └── kotlin/
│           ├── EarGuardService.kt         # Foreground service, AlarmManager, TTS, audio ducking
│           └── com/example/MainActivity.kt # Midnight Aurora UI, timer selector, permission flow
├── shared/                                # Kotlin Multiplatform shared module template
├── gradle/
│   └── libs.versions.toml
└── settings.gradle.kts
```

---

## Permissions Explained

EarGuard only declares the permissions required for background audio monitoring and lock-screen wake checks (and **no** network/internet permission):

| Permission | Purpose |
| --- | --- |
| `FOREGROUND_SERVICE` | Runs monitoring reliably in the background while keeping a visible notification. |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Declares the monitoring foreground service type (`specialUse`) required on newer Android versions. |
| `POST_NOTIFICATIONS` | Displays the ongoing status notification and the high-priority **"I am awake"** alert. |
| `WAKE_LOCK` | Briefly wakes the screen when issuing the sleep check alert. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Opens the system prompt so Android doesn't kill the timer mid-session. |

---

## Device Setup (OEM Battery Restrictions)

Some Android skins (especially **Realme UI / ColorOS / OxygenOS / MIUI**) aggressively restrict background activity even after disabling standard battery optimization.

For reliable 5 / 8 / 13-minute checks:
1. Tap **Allow Background Battery** inside EarGuard and allow unrestricted battery usage.
2. In your phone's **App Info → EarGuard → Battery usage**, also enable **Allow background activity** (or equivalent "No restrictions" setting).
3. Make sure **Notifications** are enabled for EarGuard (including high-priority/lock-screen alerts).

---

## Install from GitHub

**Requirements:**
- Android Studio (with JDK 11+) and Android SDK (`minSdk = 26`, `compileSdk = 37`, Kotlin `2.4.21`)
- An Android phone with **USB Debugging** enabled (physical device recommended for earphone, screen-off alarm, and TTS testing)

### Option 1: Using Android Studio (Easiest)
1. Clone the repository:
   ```bash
   git clone https://github.com/k20abhinav-08/EarGuard-Sleep-Audio.git
   ```
2. Open the cloned `EarGuard-Sleep-Audio` folder in **Android Studio**.
3. Wait for Gradle sync to finish.
4. Connect your Android phone via USB and click **Run ▶**.

### Option 2: Command Line (Build & Install Directly)
With your phone connected via USB (`adb` enabled):

```bash
git clone https://github.com/k20abhinav-08/EarGuard-Sleep-Audio.git
cd EarGuard-Sleep-Audio

# macOS / Linux / Git Bash
./gradlew :androidApp:installDebug

# Windows (PowerShell / CMD)
gradlew.bat :androidApp:installDebug
```

### Option 3: Build the Debug APK Only
```bash
./gradlew :androidApp:assembleDebug
```
The APK will be generated at:
```text
androidApp/build/outputs/apk/debug/androidApp-debug.apk
```
Copy it to your phone to install, or run:
```bash
adb install androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

### Run Unit Tests (Shared Module)
```bash
./gradlew :shared:testAndroidHostTest
```

---

## Roadmap & Ideas

- Gentle chime / volume fade option before the spoken alert
- Screenshots & short demo GIF
- Guided in-app battery optimization tips for Realme / Xiaomi / Oppo devices
- Unique `applicationId` (currently `com.example` from the project template)
- Configurable grace-period and auto-shutdown durations
- Clean up `EarGuardService.kt` path under `com/example/` to match its package declaration

---

## Status

Active personal Android utility project tested on a physical **Android 11 (API 30)** device with both wired/Bluetooth playback and desktop-mode browser audio.
