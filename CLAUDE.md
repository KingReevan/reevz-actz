# Reevz Actz

## What this project is

Reevz Actz is a **personal Android app** for my own phone: each night I write down what I'd like
to do tomorrow (Plan), and the next day Home shows that list so I can cross things out. They're
not tasks — I may or may not do them. Only the past seven days are kept.

**The product spec is [`docs/SPEC.md`](docs/SPEC.md) — read it before working on any feature.** It
is my brief (and later additions) verbatim plus decisions D1–D8. Keep the app minimal: do not invent features beyond it;
where it is silent or ambiguous, ask.

Siblings with the same stack and conventions: Godfather Reevz (`..\GodfatherReevz`), Reevz Habitz,
Reevz Drip (closest layout: bottom bar + Settings gear) and Reevz Mealz.

## Stack

- Kotlin + Jetpack Compose, Material 3
- Room for local persistence (KSP for its code generation)
- MVVM: `ViewModel` + `StateFlow` (or Compose state for Plan's draft), each ViewModel with a
  `Factory` built with `viewModelFactory { initializer { ... } }`. No DI framework — the database
  comes from `ReevzActzApplication.database`.
- Local-first, offline. **No backend, accounts, cloud, analytics or AI** unless I ask. (Asked
  2026-12-13: Neon Postgres as a cloud backup, to sync with a future desktop app — see "Neon"
  below. The app itself doesn't talk to Neon yet.)

## Working rules

- Small, focused changes; don't modify unrelated files; preserve existing behaviour.
- Explain the reason before an architectural change or a new dependency.
- Don't silently change project-wide configuration (Gradle files, version catalog,
  `gradle.properties`, manifest, theme). If one is genuinely needed, call it out.
- **Never claim a feature works without verifying it.** If verification didn't run or failed, say
  so plainly with the output.

## Build and verify

Windows / PowerShell:

```
.\gradlew.bat assembleDebug          # compile the app
.\gradlew.bat testDebugUnitTest      # host unit tests (DaysTest, PlanTest, ThemeColorsTest)
.\gradlew.bat lintDebug              # Android lint (only "newer version" warnings are expected)
```

Instrumented tests (`connectedDebugAndroidTest`): `ActDaoTest` (in-memory Room) and `AppFlowsTest`
— end-to-end through the real Activity and **the real database, which it wipes before every
test**. It pins `TodayClock.instance.now` and moves it by hand to see a plan become the next day's
Home. Add a flow there when adding or changing a user-facing flow.

**Run instrumented tests on the emulator only** (`$env:ANDROID_SERIAL="emulator-5554"`, AVD
`habitz_test`, API 34): `connectedAndroidTest` uninstalls the app and `AppFlowsTest` wipes the
database — on the phone that would delete my plans. Wake and unlock the emulator first
(`adb -s emulator-5554 shell "input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard"`). The emulator
allows `adb root`, so its clock can be moved (`settings put global auto_time 0; date MMDDhhmmYYYY.ss`)
to see a day change for real — put `auto_time` back to 1 afterwards.

Target phone: **Nothing Phone (2a), Android 16 (API 36)**, adb serial `00050146M001006`. Update it
with `adb -s 00050146M001006 install -r app/build/outputs/apk/debug/app-debug.apk` (keeps data).
adb lives in `%LOCALAPPDATA%\Android\Sdk\platform-tools` (not on PATH). The phone's font scale is
1.15. Its language is English (UK), so times show in **24-hour** format ("04:00"); the emulator
shows 12-hour ("4:00 AM") — tests must format times with `formatHour` and
`DateFormat.is24HourFormat`, never hard-code either. (The full suite passed on the phone on
2026-11-28, before it held any plans.) In Git Bash, prefix adb commands that take device paths with `MSYS_NO_PATHCONV=1`.

## How it works

- **"Today" comes only from `util/TodayClock`** — never `LocalDate.now()`. A day starts at the
  "New day starts at" hour (D1), not midnight: `dayAt(now, hour)` in `util/Days.kt`. `today` is
  null until `tick(hour)` first runs; MainActivity starts it once settings are read (and restarts
  it on foreground, clock/zone/date changes and a new hour) and holds the first frame until then.
  Plan's day is always `today + 1`.
- `data/` — Room schema v1: `acts` (one row per planned activity: `day` as epoch day, `position`,
  `text`, `done`) and `app_settings` (`dayStartHour`). `ActDao.replaceDay` saves a day's plan in
  one transaction via the pure `planRows` (trims, drops blanks, keeps an existing text's `done`;
  `tidyText` is the per-line rule). `toggleDone` flips in SQL so a double tap can't stick.
  `carryOver` = `replaceDay` (tomorrow) + `deleteAct` (today's row) in one transaction, so a
  carried activity is never lost or doubled. `addAct` appends one act at `nextPosition` (D8).
- `ReevzActzApplication` — `appScope`; `savePlan` and `addAct` queue on one channel
  (`listWrites`) so they land in the order made and finish even if the screen goes away (with
  `carriedId`, the save is a `carryOver`); on every new day, deletes days older than
  `oldestKeptDay(today)` (seven past days kept).
- `ui/plan/` — `PlanDraft` (pure: ≥4 boxes, stable row ids, add/clear/carry-over rules, pinned by
  `PlanTest`) held in `PlanViewModel` as Compose state, loaded once per day planned, saved on each
  change. **Anything that adds to tomorrow's plan must go through the draft** (`carryOver` does):
  a write straight to the database is undone by the next keystroke's save. The shell creates the
  one `PlanViewModel` and hands it to both Plan and Home.
  `PlanScreen`: Enter/Next moves to the next box (a typed line break does too), + focuses the new box.
- `ui/home/` — today's acts: tap to cross out (`combinedClickable` with Checkbox role +
  `toggleableState` semantics, haptics); hold for the one-item "Carry over" menu (D7), which calls
  `PlanViewModel.carryOver` — the act leaves today and lands in tomorrow's boxes. Under the list,
  `AddForToday` (D8): Enter or its + calls `HomeViewModel.addNewAct` (text held in the VM as
  Compose state, so it survives tab switches) and the box stays focused for the next one;
  `BringIntoViewRequester` keeps it above the keyboard as the list grows. Today is never Plan's
  draft day, so adding straight to the database is safe here.
- `ui/settings/` — "New day starts at" (radio dialog, 12–6 AM, phone's 12/24 h format) and the past
  seven days (`groupHistory`, `HistoryDay`).
- `ui/ReevzActzApp` — shell: `AppHeader` (dot-matrix title "Today"/"Tomorrow" + date, gear),
  `NavigationBar` with Home/Plan; Settings is full-screen with a back arrow. Navigation is state +
  `when`, no library.
- `ui/theme/` — `NothingLightScheme` / `NothingDarkScheme`, following the phone (D3); no dynamic
  colour. Red is for accents only. Contrast pinned by `ThemeColorsTest` — run it after touching any
  colour. `DotMatrixFont` = Doto read through `FontVariation` (experimental API, opted in).

## Data rules

- Stored locally in Room (`reevz-actz.db`). **No backups** (D6): `allowBackup="false"` and the
  backup/extraction rules exclude everything.
- Once real plans are on the phone the schema is frozen: changes need a version bump + migration
  (`@AutoMigration` where additive, schemas exported to `app/schemas/` and committed). Never
  `fallbackToDestructiveMigration`.
- Don't delete user data except by the seven-day rule.

## Neon (cloud backup — set up 2026-12-13, not used by the app yet)

- Linked by `neon init` (Neon CLI: `npm i -g neon`) to project `silent-queen-33954804`
  ("reevz-neon-project"), org `org-proud-grass-03287472`, branch `production`, database `neondb`.
  The link is in `.neon` (git-ignored).
- **Credentials are in `.env.local`** (`DATABASE_URL`, `DATABASE_URL_UNPOOLED`, …), git-ignored.
  Never print, paste or commit them, and never build them into the APK (anyone with the APK could
  read them).
- `neon.ts` + `package.json` (`@neon/config`, `@neon/env`) are Neon's branch policy for the CLI;
  `node_modules/` is git-ignored. Not part of the Android build.
- Neon skills and MCP server: the `neon-postgres` Claude Code plugin (user scope).
- Sync is not designed yet: how each device signs in, what syncs, conflicts between devices, and
  whether the 7-day rule applies in the cloud. Ask before building it; D6 stands until then.

## Toolchain notes (from the siblings — read before touching Gradle)

- AGP 9.3.3, Gradle 9.5.0, Kotlin 2.2.10, Compose BOM 2026.02.01, Room 2.8.4, KSP 2.2.10-2.0.2.
  Kept in step with the sibling apps on purpose (lint's "newer version" warnings are expected).
- There is no `org.jetbrains.kotlin.android` plugin: AGP 9 compiles Kotlin itself.
- **`android.disallowKotlinSourceSets=false` in `gradle.properties` is load-bearing** (KSP).
- `minSdk` 26 (java.time without desugaring; adaptive icon only, no bitmaps). Java 17.
- If resources seem to go missing after moving resource folders, `.\gradlew.bat clean` — the
  incremental resource merge can go stale.

## Generated assets — edit the script, not the output

- `tools/fetch_icons.py` → `res/drawable/ic_*.xml` (Material Symbols Rounded, Apache 2.0).
- `tools/fetch_fonts.py` → `res/font/doto.ttf` (SIL OFL).
- `tools/make_icon.py [preview.png]` → the adaptive launcher icon: a dancing pictogram (disco
  point) in white with Nothing's red dot for a head, on black with a faint dot grid; a monochrome
  layer for Nothing OS themed icons. Licences: `docs/THIRD_PARTY.md`.
