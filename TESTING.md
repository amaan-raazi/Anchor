# Testing Anchor on a phone

Run the automated checks first; there is no phone or emulator run in them. Install an update over the existing app so its stored data remains. Allow notifications and exact alarms when Android offers them, and disable battery optimisation for Anchor while testing. Android Clock remains your alarm; Anchor never rings.

## Setup

On a fresh install the setup card lists what is still to grant and disappears once everything is on. The app must appear under Settings › Apps › Special access › Usage access.

## Block start

In settings, enable the accessibility service, choose two apps in the picker, set the budget to hourly 5m. Set the anchor to two minutes from now and lock the screen. When the anchor passes, open Anchor: the today card reads `0/5m this hour` with `end`. Tap `end`, then `start`: the line returns.

## Budget

Use a blocked app for about a minute, leave it, and see the today card read `1/5m this hour`. Keep using it: at five minutes the stop screen covers the app with its name, "back HH:00" and "5/5m this hour · back HH:00"; ok goes home, and it stays that way until the next clock hour. Tap **end** on the today card: the app opens normally.

## Blocking off

Switch the accessibility service off in system settings. The setup card reappears with "app blocking"; blocked apps open. Switch it back on and they stop again.

## Health connect fill

With the band worn and Health Connect read access granted, open Anchor after a night's sleep. The today card shows the session end as the wake with "woke · zepp", and the block has started if it had not. A nap later in the day must not change the wake. Reads are throttled to once every six hours; granting the permission forces one.

## Recovery proposal

Have three consecutive band wakes at least an hour late (real days, or seed the wake log in a debug build). The recovery card appears with a ladder preview. **not now** hides it for three days. **start plan** moves the anchor alarm to the temporary wake; the next on-time morning moves the ladder one step and the card gives the reason. Being late by more than the grace plus one step re-bases the plan to that wake. One on-time morning at the anchor ends the plan and the today card says "back on HH:MM".

## Pause

Pause for one day: the notification disappears, the block ends, the anchor alarm does not fire. Resume: everything returns.

Record the phone model, Android version, battery optimisation setting, notification permission, exact-alarm setting and observed times for each run.
