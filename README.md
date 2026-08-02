# Anchor ⚓⚓⚓⚓

![local tests passing](https://img.shields.io/badge/local%20tests-passing-966FD6)

Anchor is a small Android app that helps me quantify time.

## The WHY

I kept losing both time and motivation to an awful sleep schedule and focussing on too many things at once while the day slipped by. Anchor is designed to (somewhat!) remedy that.


THIS IS NOT AN ALARM SUBSTITUTE (we have enough of those!). Anchor is supposed to help build routine (read: wishful thinking).

## The HOW 

One wake anchor determines bedtime, wind-down and the usable day. The app shows progress through that day rather than only a clock time. It stays deliberately small, local and low maintenance.

**Fair disclosure: The app has intentionally narrow scope to be sustainable, and a fair few design choices reflect my own personal solutions!**

## Current capabilities

- Day progress in the app, a persistent notification and a home-screen widget
- Purple ring with purple, white or black widget text
- One passive wind-down reminder
- Out-of-bed checks 20, 40 and 60 minutes after the wake anchor
- Seven-day wake history and a held-day streak
- Optional gradual movement towards a target anchor
- One active focus task with elapsed time
- An option to pause for a set number of days

The default sleep target is eight hours and the default wind-down period is 30 minutes.

## Privacy

Nothing leaves your device, ever! See [PRIVACY.md](PRIVACY.md).

## Build

Open the project in Android Studio, or IntelliJ IDEA with the Android plugin and an Android SDK configured.

```bash
./gradlew test lint assembleDebug assembleRelease
./gradlew connectedDebugAndroidTest
```

Further implementation details are in [TECHNICAL.md](TECHNICAL.md).

## Status

Anchor was built over a weekend, so it is exceptionally (not) well-engineered.

Licensed under the [MIT License](LICENSE.txt).
