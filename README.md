# PillowDrop

[![Android CI](https://github.com/josuetorressibaja/pillowdrop/actions/workflows/android-ci.yml/badge.svg)](https://github.com/josuetorressibaja/pillowdrop/actions/workflows/android-ci.yml)
[![Language](https://img.shields.io/badge/Language-Kotlin%202.0-7f52ff?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20%7C%20Material%203-4285f4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Android](https://img.shields.io/badge/Android-10%2B%20(API%2029--35)-3ddc84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/)
[![Tests](https://img.shields.io/badge/Tests-13%20Passing-brightgreen?style=flat-square)](#testing)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow?style=flat-square)](https://opensource.org/licenses/MIT)

A nighttime shutdown routine for Android, built and tested for the Samsung Galaxy S25 (One UI). It hangs up a WhatsApp call and closes the apps you chose at a set duration, at a set hour or when the battery runs low, so you do not wake up to a dead, overheated phone after falling asleep on a call or with dozens of apps left open.

It uses no root and no Accessibility clicking: a `NotificationListenerService` reads the ongoing call notification and fires its own hang-up action, and exact alarms keep the timer alive while the screen is off. Everything stays on the device, and the app has no network permission.

> **Status:** The code builds and its unit tests pass in CI. Validation on a physical Galaxy S25 (lock-screen hang-up and overnight battery) is still in progress.

---

## Features

- **WhatsApp call hang-up:** Detects ongoing calls from `com.whatsapp` and `com.whatsapp.w4b` and fires the notification's hang-up `PendingIntent`, using the `Notification.CallStyle` intent or an action button labelled in English or Spanish. Missed-call and ringing notifications are ignored.
- **Contact whitelist:** A simple keyword (for example `alex`) matches the contact name shown by WhatsApp. Matching ignores accents, emojis, punctuation and casing, so `alex` matches `"Álex 🌙"`. Daytime and work calls are left alone.
- **Two timer modes:** Hang up after **X minutes** (15 to 120, plus a 60-second lock-screen test) or at a **fixed hour** (for example `03:00`). The timer can arm itself when a whitelisted call starts inside a night window.
- **Battery guard:** Runs the routine when the battery drops to a threshold (15% by default) while unplugged.
- **Gentle warning and snooze:** Two minutes before the hang-up the phone vibrates (no sound that could leak into the call), and the notification offers `+30 min` and `Cancel`.
- **Hang-up retries:** If the hang-up action fails, the app retries three times, vibrates, shows a failure notification and re-arms one follow-up timer five minutes later.
- **App closer:** Optionally closes background processes of the apps you select, or of every non-protected app, after the call ends. Alarm and clock apps, the dialer, system UI, launchers, keyboards and PillowDrop itself are always protected.
- **Optional wake-up alarm:** After the routine (hang-up and app closer) the phone can ring an alarm, either right away or 5, 15 or 30 minutes later, optionally only when the routine was triggered by low battery. It plays the default alarm sound on the alarm stream (audible in silent mode, allowed through Do Not Disturb) with rising volume and vibration, offers `Stop` and `Snooze 10 min`, and stops by itself after 10 minutes. The pending alarm can be cancelled from the summary notification and survives a reboot.
- **Permission dashboard:** Live status and one-tap links for notification access, notifications, exact alarms and the One UI battery optimization exemption.
- **Spike Lab:** An in-app log of `StatusBarNotification` metadata with controls to hang up now or in 60 seconds, to verify the behavior on the locked screen.

---

## How It Works

1. **Detect:** `PillowDropNotificationService` watches WhatsApp notifications and keeps the ongoing call in `WhatsAppCallRegistry`.
2. **Schedule:** `ShutdownScheduler` sets exact alarms with `setExactAndAllowWhileIdle` and stores the active timer in DataStore, so it survives reboots (`BootReceiver`).
3. **Execute:** When the alarm fires, `ShutdownAlarmReceiver` holds a short wake lock and runs `ShutdownCoordinator`: hang up, wait for WhatsApp to leave its call state, then close apps.
4. **Cancel:** If either person hangs up first, the call notification disappears and the auto-armed timer is cancelled, so no orphaned timer ends a later call.

---

## Project Structure

```text
pillowdrop/
├── LICENSE                                      # MIT License
├── build.gradle.kts                             # Plugin versions for the whole build
├── settings.gradle.kts                          # Repositories and the :app module
├── gradle/libs.versions.toml                    # Version catalog (AGP, Kotlin, Compose BOM, DataStore, coroutines)
├── .github/workflows/android-ci.yml             # CI: runs the unit tests and assembles the debug APK
└── app/src/
    ├── main/java/com/josuetorres/pillowdrop/
    │   ├── MainActivity.kt                      # Edge-to-edge entry point
    │   ├── domain/
    │   │   ├── action/                          # CallController and ShutdownAction interfaces
    │   │   ├── model/                           # ShutdownSettings, ActiveTimerState, TimerMode
    │   │   └── util/                            # ContactNormalizer and TimeWindowCalculator (pure Kotlin)
    │   ├── data/
    │   │   ├── apps/                            # InstalledAppsRepository and ProtectedAppsPolicy
    │   │   ├── diagnostics/                     # DiagnosticLogStore ring buffer
    │   │   └── preferences/                     # DataStore settings repository
    │   ├── service/
    │   │   ├── PillowDropNotificationService.kt # Call listener and battery guard
    │   │   ├── WhatsAppCallRegistry.kt          # Call detection and hang-up trigger lookup
    │   │   ├── WhatsAppCallHandler.kt           # Fires the hang-up PendingIntent
    │   │   ├── BackgroundAppCloser.kt           # killBackgroundProcesses on selected apps
    │   │   ├── ShutdownCoordinator.kt           # Hang up, retry, settle, close apps
    │   │   ├── ShutdownScheduler.kt             # Exact alarms, snooze and cancel
    │   │   ├── ShutdownAlarmReceiver.kt         # Warning, execute, snooze and cancel actions
    │   │   ├── WakeAlarmReceiver.kt             # Receives the wake-up alarm (setAlarmClock)
    │   │   ├── WakeAlarmService.kt              # Rings the alarm: sound, vibration, stop and snooze
    │   │   ├── NotificationHelper.kt            # Timer, warning and summary notifications
    │   │   ├── PermissionChecker.kt             # Permission status for the dashboard
    │   │   └── BootReceiver.kt                  # Re-arms the timer and the wake-up alarm after a reboot
    │   └── ui/
    │       ├── screens/                         # Timer, AppsSelector, Permissions and SpikeLab screens
    │       ├── theme/                           # Dark Material 3 theme for dark bedrooms
    │       ├── MainViewModel.kt
    │       └── PillowDropApp.kt                 # Navigation shell
    └── test/java/com/josuetorres/pillowdrop/    # Unit tests for the pure Kotlin logic
```

---

## Getting Started

### Prerequisites

- Android Studio (Ladybug or newer) with the Android 15 (API 35) SDK and Platform-Tools.
- JDK 17 or newer (the one bundled with Android Studio works).
- An Android 10+ device with USB debugging enabled. The project targets the Samsung Galaxy S25.

### Build

```bash
git clone https://github.com/josuetorressibaja/pillowdrop.git
cd pillowdrop
```

Open the folder in Android Studio and wait for the Gradle sync. To build from the command line with a local Gradle 8.11.1:

```bash
gradle assembleDebug
```

### Run

1. Enable **Developer options** and **USB debugging** on the phone, connect it and press **Run**.
2. Open the **Permisos** tab and grant notification access, notifications, exact alarms and the battery exemption. On sideloaded APKs the notification access toggle may be disabled: open **Settings → Apps → PillowDrop → ⋮ → Allow restricted settings** first.
3. In the timer tab, set the contact keyword (it is empty by default) and the timer mode.
4. To verify the hang-up, open **Spike Lab**, place a test WhatsApp call, tap **Colgar en 60s (bloqueo)**, lock the screen and wait for the call to end.

---

## Testing

The unit tests cover the pure Kotlin logic and run without a device:

```bash
gradle testDebugUnitTest
```

| Module | Test File | Tests | What It Checks |
| :--- | :--- | :---: | :--- |
| **Contact matching** | `domain/util/ContactNormalizerTest.kt` | 4 | Accent, emoji and casing normalization, whitelist matching, blank keywords and bilingual hang-up button labels without false positives. |
| **Night window** | `domain/util/TimeWindowCalculatorTest.kt` | 3 | Night windows that cross midnight, the next target hour and countdown formatting. |
| **Protected apps** | `data/apps/ProtectedAppsPolicyTest.kt` | 2 | Alarm, clock, system, launcher and own packages stay protected, regular apps do not. |
| **Wake-up alarm** | `domain/util/WakeAlarmPolicyTest.kt` | 4 | Off by default, rings after any trigger when enabled, low-battery-only mode, trigger time with delay and minimum lead. |
| **Total** | **4 suites** | **13** | **All passing** |

GitHub Actions runs the tests and assembles the debug APK on every push and pull request.

---

## License

This project is licensed under the [MIT License](LICENSE).

---

Created by **Josue Torres Sibaja** · [Portfolio](https://josuetorressibaja.com/) · [LinkedIn](https://www.linkedin.com/in/josuetorressibaja/) · [Email](mailto:dev.josue.torres@gmail.com)
