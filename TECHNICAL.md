# Technical notes

## Stack

- Kotlin and Jetpack Compose
- Material 3
- AndroidX DataStore
- `minSdk 26`, `targetSdk 36`
- JDK 17
- No internet permission

## Design

`AnchorConfig` stores the wake anchor, sleep target and wind-down duration. Bedtime and wind-down start are derived values.

Day phases use circular minute arithmetic, which avoids special handling around midnight. Reminder scheduling uses local dates and time zones, including daylight-saving transitions.

Android Clock is responsible for wake alarms. Anchor schedules one wind-down notification and out-of-bed checks at anchor plus 20, 40 and 60 minutes. Confirming **I'm out** records the time and suppresses later checks.

The optional anchor target advances by 30 minutes after at least five successful days in a seven-day window and at least seven days since the previous move. Paused days are ignored.

The persistent notification and home-screen widget update every ten minutes. A foreground service runs only during an active focus session.

Configuration, wake logs, focus state, pause history and shift state are stored in DataStore. Per-widget text colour is stored in local preferences. Backup and device-transfer extraction are disabled.

## Structure

```text
core/       Time, phase and shift logic
data/       DataStore persistence
reminder/   Wind-down and out-of-bed scheduling
focus/      Focus session service and action
notify/     Persistent notification
tick/       Batched surface refreshes
widget/     Home-screen widget rendering
ui/         Compose interface and view model
```

## Testing

- `TimeLogicTest` covers phase arithmetic, formatting, reminders, time zones and pauses.
- `AnchorShiftTest` covers the gradual-shift gate and clock wrapping.
- `AnchorAndroidTest` covers privacy flags, receiver exposure, persistence and nested settings.

```bash
./gradlew test
./gradlew lint
./gradlew assembleDebug assembleRelease
./gradlew connectedDebugAndroidTest
```

Physical-device testing is still required for manufacturer power management, notification presentation and reboot behaviour.
