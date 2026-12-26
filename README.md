# Summit

A black-and-gray Android app that runs your whole day: timetable, tasks, goals, habits, practice,
markets, news, breaks and an offline AI. Kotlin and Jetpack Compose. No account, no server.

## What's inside

| Tab | What it does |
| --- | --- |
| **Today** | Current block with a second-by-second countdown, the day on one strip, daily score, tasks, habits, goals |
| **Plan** | My day and School timetables (paste as text or add blocks), and Tasks |
| **Goals** | Goals with why, strategy, deadline and milestones; habits with streaks |
| **Explore** | Practice (chess, maths, AI), Markets, News, Watch |
| **Ask** | Offline AI that knows your plan |

- **Vibration alarms.** Each block can vibrate when it starts, also in silent mode. It never plays a sound.
  Turn "School is on" off in the holidays.
- **Voice tasks.** Uses Android speech recognition. "And" starts a new task and a day said once covers them all:
  *"tomorrow I have to finish the deck and practise guitar and call papa at 6 pm"* makes three tasks. Hinglish works too.
- **Live notification.** Now, next, countdown, progress, open tasks and milestones, with Add task, Speak and Block done.
- **Charts.** Live candles from 1 minute to 1 week with volume and EMA 20/50. Pinch to zoom, drag to scroll back,
  hold for exact prices, double tap to return to now, and full screen in landscape.
- **Breaks.** Fun videos open with a timer, and the phone vibrates when it ends.

## Build

Needs JDK 17 and the Android SDK (platform 34). Set `ANDROID_HOME`, or put `sdk.dir=...` in `local.properties`.

```
gradlew.bat installRelease      # smooth build for your phone (USB debugging on)
gradlew.bat testDebugUnitTest   # tests
```

`release` is signed with this PC's debug key so it installs without setup. Create a real keystore before
publishing it anywhere.

## Offline AI

Open **Ask** and download a model once: **Smart** (Qwen2.5 1.5B, 1.6 GB) or **Fast** (Qwen2.5 0.5B, 547 MB).
A Gemma `.task` file can be imported instead. Questions about your own plan are answered from the database,
so they are exact and work without a model.

## If alarms stop

Set the app's battery mode to Unrestricted. Xiaomi, Realme, Oppo and Vivo phones also need Autostart turned on.

## Data sources

Delta Exchange India (live candles for coins, gold and silver), Yahoo Finance (indices and stocks, can be delayed), Google News RSS, YouTube channel feeds and embedded player,
[Lichess puzzle database](https://database.lichess.org/#puzzles) (CC0). These are public feeds without a contract, so
one may change or stop; the last copy is kept for offline use. Fonts: Bricolage Grotesque and Figtree (OFL).
