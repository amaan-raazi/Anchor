# Anchor ⚓

A one-stop app block and sleep-routine helper for Android. Small, local, and deliberately boring.

## The loop

1. **Wake.** The Zepp band records it. Anchor reads the end of the night's sleep from Health Connect; nothing to tap.
2. **Block.** At the wake anchor, or earlier if the band says you are up, today's block starts on its own: the chosen apps share one budget, either so many minutes per hour or so many per day, until the next anchor. Over budget, a stop screen covers the app and sends you home.
3. **See screen time.** Today's total sits in the persistent notification and on the home screen.
4. **Recover when you slip.** After three consecutive days of waking an hour or more late, Anchor proposes a plan: a ladder of wake times from where you are back to the anchor. Accept it and the app climbs one step each on-time morning, holds when you are late, and ends after one on-time morning at the anchor itself.
5. **Pause** for holidays.

Nothing rings, nothing asks. That is the whole app.

## Details that matter

- **Blocking** uses Android's Accessibility service and is best-effort. You can switch it off in system settings at any time; the home screen says so when you do. System apps and the launcher are never blocked. `end` on the home screen stops today's block; `start` begins it by hand.
- **Wake times** come only from the band through Health Connect (read-only): the longest sleep session ending that day; naps under three hours are ignored. A day without a session is unknown, counts for nothing, and holds a recovery plan. Reads happen at most every 15 minutes with the app open and every six hours in the background. If the band is flat, that day is simply blank.
- **Bed time** is the anchor minus the sleep target. Nothing else is configurable.
- **No advice.** The app shows facts and offers one action at a time.

## Build

Open the project in Android Studio, or IntelliJ IDEA with the Android plugin and an Android SDK configured. Gradle needs a JDK 17: set `org.gradle.java.home` in your user-level `~/.gradle/gradle.properties` if your default Java is older.

```bash
./gradlew test lint assembleDebug assembleRelease
./gradlew connectedDebugAndroidTest
```

Implementation notes are in [TECHNICAL.md](TECHNICAL.md), device checks in [TESTING.md](TESTING.md), privacy in [PRIVACY.md](PRIVACY.md).

## Status

Anchor was built over a weekend, so it is exceptionally (not) well-engineered.

Licensed under the [MIT License](LICENSE.txt).
