# Reevz Actz

## What this project is

Reevz Actz is a **personal Android app** for my own phone: each night I write down what I'd like
to do tomorrow (Plan), and the next day Home shows that list so I can cross things out. They're
not tasks — I may or may not do them. The phone keeps the past seven days; once signed in, the
cloud keeps every day and syncs it with my other devices: the desktop app (D10) is in
`C:\Users\reeva\OneDrive\Desktop\reevz_actz_desktop` (Node + a web page; its own CLAUDE.md). A
change to sync, the cloud table or a rule both apps follow must be made in both.

**The product spec is [`docs/SPEC.md`](docs/SPEC.md) — read it before working on any feature.** It
is my brief (and later additions) verbatim plus decisions D1–D9. Keep the app minimal: do not invent features beyond it;
where it is silent or ambiguous, ask.

Siblings with the same stack and conventions: Godfather Reevz (`..\GodfatherReevz`), Reevz Habitz,
Reevz Drip (closest layout: bottom bar + Settings gear) and Reevz Mealz.

## Stack

- Kotlin + Jetpack Compose, Material 3
- Room for local persistence (KSP for its code generation)
- MVVM: `ViewModel` + `StateFlow` (or Compose state for Plan's draft), each ViewModel with a
  `Factory` built with `viewModelFactory { initializer { ... } }`. No DI framework — the database
  comes from `ReevzActzApplication.database`.
- Local-first: everything works offline and signed out. **No analytics or AI**, and no other
  backend, accounts or cloud beyond the one I asked for (2026-12-13): Neon Auth + the Neon Data
  API, for cloud backup and sync (D9) — see "Neon" below.
- Networking is the platform's own `HttpURLConnection` + `org.json` (no HTTP library).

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
.\gradlew.bat testDebugUnitTest      # host unit tests (DaysTest, PlanTest, ThemeColorsTest, CloudFormatTest)
.\gradlew.bat lintDebug              # Android lint (only "newer version" warnings are expected)
```

Instrumented tests (`connectedDebugAndroidTest`): `ActDaoTest` (in-memory Room), `MigrationTest`
(a real v1 file opened by v2), `CloudSyncTest` (the sync engine against in-memory Room and a fake
cloud) and `AppFlowsTest` — end-to-end through the real Activity and **the real database, which it
wipes before every test** (after signing the app out of the cloud, so it never syncs). It pins
`TodayClock.instance.now` and moves it by hand to see a plan become the next day's Home. Add a
flow there when adding or changing a user-facing flow. Seed days with `ActDao.plan(day, texts…)`
(`TestData.kt`).

**Run instrumented tests on the emulator only** (`$env:ANDROID_SERIAL="emulator-5554"`, AVD
`habitz_test`, API 34): `connectedAndroidTest` uninstalls the app and `AppFlowsTest` wipes the
database — on the phone that would delete my plans. Wake and unlock the emulator first
(`adb -s emulator-5554 shell "input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard"`; if every
AppFlowsTest fails with "No compose hierarchies found", it re-locked: also `svc power stayon true`
and `locksettings set-disabled true`). The emulator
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
- `data/` — Room schema v2: `acts` (one row per activity: `day` as epoch day, `position`, `text`,
  `done`; `uuid` = its id on every device and in the cloud; `deleted` = removed but the cloud not
  told yet; `dirty` = count of changes not yet synced) and `app_settings` (`dayStartHour`). Every
  screen query filters `deleted = 0`; every change bumps `dirty`. `ActDao.savePlan(day, boxes,
  removed)` saves Plan in one transaction via the pure `planChanges`: **a box is its activity**
  (box id = uuid), so editing a box edits that row (keeping `done`), a blank or removed box marks
  its row deleted, and only changed rows are written (`tidyText` is the per-line rule).
  `toggleDone` flips in SQL so a double tap can't stick. `carryOver` = `savePlan` (tomorrow) +
  `remove` (today's row) in one transaction, so a carried activity is never lost or doubled.
  `addAct` appends one act at `nextPosition` (D8). Sync side: `unsynced`, `markSynced(id, sent)`
  (only if nothing changed since), `forgetSyncedRemovals`, `markAllUnsynced`, `applyRemote`.
- `ReevzActzApplication` — `appScope`; `savePlan`, `addAct` and the sync's pulls queue on one
  channel (`listWrites`; `inListOrder` for a result) so they land in the order made and finish
  even if the screen goes away (with `carriedId`, the save is a `carryOver`); a local write then
  calls `cloud.syncSoon()`. On every new day, deletes days older than `oldestKeptDay(today)`
  (seven past days kept; signed in, not before the cloud has them).
- `sync/` — cloud backup and sync (D9). `CloudSync` (`app.cloud`): idle while signed out; a sync
  pushes `dirty` rows (upsert), then pulls rows changed since the stored cursor (cloud
  `updated_at`, with a 10 s overlap; only the phone's week) and applies them in line with local
  writes; a row with unsent changes here is left alone (the last change to reach the cloud wins).
  Runs 1.5 s after a local change, on foreground and every minute while on screen
  (MainActivity). Pulled changes go out on `remoteChanges` for Plan. `NeonCloud` = HTTP to Neon
  Auth (session cookie → `get-session` → 15-min JWT in `set-auth-jwt`) and the Data API;
  `CloudStore` = the session and cursor in private prefs (never the password or JWT);
  `CloudFormat` = the pure parsing, pinned by `CloudFormatTest`.
- `ui/plan/` — `PlanDraft` (pure: ≥4 boxes, box id = activity uuid, add/clear/carry-over rules,
  `withRemote` merges another device's changes; pinned by `PlanTest`) held in `PlanViewModel` as
  Compose state, loaded once per day planned (in line with `listWrites`), saved on each change
  with the boxes taken away. **Anything that adds to tomorrow's plan must go through the draft**
  (`carryOver` does): Plan saves from the boxes. The shell creates the one `PlanViewModel` and
  hands it to both Plan and Home.
  `PlanScreen`: Enter/Next moves to the next box (a typed line break does too), + focuses the new box.
- `ui/home/` — today's acts: tap to cross out (`combinedClickable` with Checkbox role +
  `toggleableState` semantics, haptics); hold for the one-item "Carry over" menu (D7), which calls
  `PlanViewModel.carryOver` — the act leaves today and lands in tomorrow's boxes. Under the list,
  `AddForToday` (D8): Enter or its + calls `HomeViewModel.addNewAct` (text held in the VM as
  Compose state, so it survives tab switches) and the box stays focused for the next one;
  `BringIntoViewRequester` keeps it above the keyboard as the list grows. Today is never Plan's
  draft day, so adding straight to the database is safe here.
- `ui/settings/` — "New day starts at" (radio dialog, 12–6 AM, phone's 12/24 h format), "Cloud
  backup" (`CloudViewModel`, `CloudSection.kt`: sign-in / create-account dialog, status, sign out)
  and the past seven days (`groupHistory`, `HistoryDay`).
- `ui/ReevzActzApp` — shell: `AppHeader` (dot-matrix title "Today"/"Tomorrow" + date, gear),
  `NavigationBar` with Home/Plan; Settings is full-screen with a back arrow. Navigation is state +
  `when`, no library.
- `ui/theme/` — `NothingLightScheme` / `NothingDarkScheme`, following the phone (D3); no dynamic
  colour. Red is for accents only. Contrast pinned by `ThemeColorsTest` — run it after touching any
  colour. `DotMatrixFont` = Doto read through `FontVariation` (experimental API, opted in).

## Data rules

- Stored locally in Room (`reevz-actz.db`), and in Neon once signed in (D9). **No Android
  backups** (D6): `allowBackup="false"` and the backup/extraction rules exclude everything
  (including the cloud session in shared prefs).
- Real plans are on the phone, so the schema is frozen: changes need a version bump + migration
  (`@AutoMigration` where additive, schemas exported to `app/schemas/` and committed), and a
  `MigrationTest` case. v1→v2 is the hand-written `MIGRATION_1_2` (rebuilds `acts`, gives each
  row a uuid). Never `fallbackToDestructiveMigration`. The cloud table must stay in step:
  `cloud/schema.sql`.
- Don't delete user data except by the seven-day rule (on the phone). In the cloud nothing is
  deleted: removals are `deleted = true`, and `authenticated` has no DELETE grant.

## Neon (cloud backup and sync — D9, built 2026-12-13)

- Linked by `neon init` (Neon CLI: `npm i -g neon`) to project `silent-queen-33954804`
  ("reevz-neon-project"), org `org-proud-grass-03287472`, branch `production`, database `neondb`
  (Postgres 18, region `aws-ap-southeast-1`). The link is in `.neon` (git-ignored).
- `neon.ts` declares `auth: true, dataApi: true` (applied with `neon deploy`); `package.json`
  (`@neon/config`, `@neon/env`) is for the CLI only, not the Android build. `node_modules/` is
  git-ignored.
- **Credentials are in `.env.local`** (`DATABASE_URL`, `DATABASE_URL_UNPOOLED`, …), git-ignored.
  Never print, paste or commit them, and never build them into the APK. The app holds only the
  public endpoints (`NEON_AUTH_URL`, `NEON_DATA_API_URL` in `sync/NeonCloud.kt`, from
  `neon neon-auth status` / `neon data-api get`): the Data API answers only a signed-in user's
  JWT, and RLS limits it to that user's rows.
- The cloud table is `public.acts` — **`cloud/schema.sql` is its source of truth** (re-runnable):
  uuid id, `user_id` default `auth.user_id()`, `updated_at` set by a trigger (server clock),
  RLS `acts_own`, `authenticated` may SELECT/INSERT/UPDATE (no DELETE), nothing for `anonymous`.
  After changing it, `neon data-api refresh-schema`. To run SQL without printing credentials,
  read `DATABASE_URL_UNPOOLED` from `.env.local` inside a script (e.g. Node with
  `@neondatabase/serverless`); `psql` isn't installed.
- Neon Auth: email + password; verification off; shared email sender (so no password reset yet).
  Sign-up needs an `Origin` header: the app sends `http://localhost`, which works because
  `neon neon-auth domain allow-localhost` is on — turning that off breaks creating an account in
  the app.
- Checked live on 2026-12-13 on the emulator with throwaway accounts (then deleted with
  `neon neon-auth user delete <id>` and their rows): v1 → v2 upgrade with plans, sign-up, phone →
  cloud, another device's changes → Plan within the minute, carry over, wrong password, sign out
  and in, offline and back. Check the same way after changing sync, and clean up test accounts.
  The desktop app's live tests do much of this: `npm run test:live` (two "computers" on the real
  cloud) and `node test/live/emulator.e2e.js` (this app on the emulator and the desktop's page,
  syncing both ways) — both passed on 2026-12-13; cleanup as its CLAUDE.md says.
- Neon skills and MCP server: the `neon-postgres` Claude Code plugin (user scope).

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
