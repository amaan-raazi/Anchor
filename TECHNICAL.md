# Technical notes

## Stack

- Kotlin and Jetpack Compose, Material 3
- AndroidX DataStore
- `minSdk 26`, `targetSdk 36`, JDK 17
- No network permission

## Model

`AnchorConfig` holds the wake anchor and the sleep target; bedtime is derived. A `RecoveryPlan` supplies a temporary wake that replaces the anchor for scheduling and for judging lateness while a plan is active (`ReminderScheduler.effectiveConfig`).

The wake log is one entry per anchor date, plus the target that was in force that day. `HealthSync` is its only writer: for any day up to today, it logs the end of the longest sleep session ending that day (sessions under three hours are ignored as naps). Health Connect is the truth: a session always overwrites the day's entry. Reads happen at most every 15 minutes while the app is open and every six hours in the background (forced on permission grant); each read covers only the time since the previous one plus a day and a half. When today's wake is filled, `DayStart.ensureBlock` starts the block if it has not started. Each read logs what it saw under the `AnchorHealth` tag (`adb logcat -s AnchorHealth`), which is the first place to look when a wake seems wrong.

## Block

`BlockDefaults` is the saved set: packages, a budget mode (hourly or daily) and the minutes. `DayStart.ensureBlock` freezes it into one `ActiveBlock` ending at the next wake occurrence, once per anchor date, from the anchor alarm, the Health Connect fill, or app resume; `start` on the home screen does the same by hand and `end` clears it. A later settings change updates the active block too, keeping the usage so far. `BudgetUsage` counts foreground time across all blocked apps as one shared pool, for the active block's date and the current local clock hour (so the hourly reset is on :00 in every zone, half-hour offsets included). `BlockBudget` is the pure arithmetic: allowance is the budget left in the applicable window, capped by the time to the end; an expired block allows everything. Apps are chosen in a full-height picker with icons and search.

The accessibility service listens to window-state changes only. It keeps the active block and usage in memory from collected flows. Entering a blocked app with no allowance shows `StopOverlay`, an accessibility overlay window drawn over the app: app name, "budget used", when it comes back (next local hour, or the end of the block for a daily budget), the usage line, and one button. Ok and back both go home. An overlay needs no background-activity exemption, so it works on every device. It is removed as soon as a non-blocked app comes to the front. With allowance, it records the start, posts a re-check for when the allowance runs out, and books the elapsed time when the app leaves the foreground. The service is user-controlled; `BlockPolicy.serviceEnabled` lets the UI say when it is off.

## Anchor alarm

One exact idle alarm at the next wake occurrence (`ReminderScheduler.schedule`). `AnchorReceiver` starts the day's block and re-arms for tomorrow. Nothing is shown; the app has no notification other than the screen-time line. Alarms from earlier versions are cancelled by request code.

## Recovery

`RecoveryPolicy.shouldPropose` scans back up to 14 days and is true when the three most recent logged, unpaused days all woke at least 60 minutes after their target. Unlogged days are skipped. The proposal can be snoozed for three days.

A plan is `desiredWake`, `temporaryWake`, `stepMinutes`, the last evaluated date and the last reason. `RecoveryEngine.evaluate` runs after a Health Connect fill, on resume and on the tick, once per anchor date and only after a wake exists or six hours have passed. `RecoveryPolicy.evaluate` yields one outcome: advance one step when on time (within the 30-minute grace), hold when late by up to one step beyond the grace, re-base to today's wake (rounded down to 15 minutes) when later than that, hold when unlogged, hold when Health Connect shows sleep more than an hour under target, done after one on-time morning at the anchor itself (reaching the last rung is not enough).

## Surfaces

`StatusNotifier` draws the persistent line: today's screen time, nothing else. It is refreshed by the 15-minute tick, by every user action, and by the blocker at most once a minute. The home screen shows a setup card until notifications, exact alarms, the accessibility service, usage access and (where available) Health Connect are all granted; the notification permission is requested on first launch, the rest open the relevant system screen. `PACKAGE_USAGE_STATS` is declared so the app is listed under Settings › Usage access. `TickReceiver` also drops expired blocks, records today's usage, fills missed wakes from Health Connect and judges recovery.

## Structure

```text
core/       AnchorConfig, wake comparison, recovery policy, formatting
data/       DataStore for schedule, wake log, recovery and pause
block/      Defaults, active block, budget arithmetic, policy, accessibility service
routine/    Day start (block) and the recovery engine
reminder/   Anchor alarm, its receiver, boot receiver
notify/     Persistent status notification
tick/       15-minute housekeeping alarm
usage/      Local screen-time snapshots
health/     Read-only Health Connect adapter and wake fill
ui/         Compose screens and view model
```

## Tests

- `TimeLogicTest`: derived times, formatting, pause ranges.
- `ReminderSchedulerTest`: next occurrence across zones and daylight-saving, anchor dates at midnight.
- `RecoveryPolicyTest`: proposal trigger, ladder, every morning outcome.
- `BlockBudgetTest`: allowance, hour and day reset, summaries, protected packages.
- `AnchorShiftTest`, `HealthConnectSleepTest`, `UsageEventAggregatorTest`: unchanged helpers.
- `AnchorAndroidTest`: privacy flags, receiver exposure, pause persistence, block defaults and start, settings reachability.

```bash
./gradlew test lint assembleDebug assembleRelease
./gradlew connectedDebugAndroidTest
```
