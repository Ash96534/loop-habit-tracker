# Personal build — schedule import/export

This branch (`personal`) adds a versioned JSON **schedule bundle** export/import
to Loop Habit Tracker. Reach it from **Settings → Backup → Export schedules /
Import schedules**.

## What a bundle is

A single `.json` file describing the *schedule definition* of every habit
(frequency, reminder, name, category, target, colour, type). It never contains
history (entries, checkmarks, scores).

```json
{
  "format": "loop-schedule-bundle",
  "version": 1,
  "exportedAt": "2026-12-31T09:12:00Z",
  "habits": [
    {
      "uuid": "9f1c...e2",
      "name": "Read 20 pages",
      "question": "Did you read?",
      "description": "",
      "category": "Learning",
      "color": { "index": 8, "hex": "#009688" },
      "type": "yes_no",
      "target": { "type": "at_least", "value": 0.0, "unit": "" },
      "frequency": { "numerator": 3, "denominator": 7 },
      "reminder": { "hour": 20, "minute": 30, "days": 127 },
      "archived": false
    }
  ]
}
```

Rules the importer enforces:

- `format` must be `loop-schedule-bundle`; `version` ≤ 1 (a newer version is
  refused with a clear message, never silently skipped).
- `uuid` required and unique in the bundle; `name` required.
- `frequency`: `denominator ≥ 1`, `0 ≤ numerator ≤ denominator`
  (`numerator == denominator` normalises to `1/1`).
- `reminder`: nullable; `hour 0..23`, `minute 0..59`, `days` bitmask `0..127`
  (`days: 0` → no reminder).
- `color.index` is authoritative on import (0..19); `hex` is informational.
- Unknown fields are ignored, so future readers stay compatible; a leading
  UTF-8 BOM (saved by Windows editors) is tolerated.
- Validation is all-or-nothing: a bad entry aborts the whole bundle with a
  message naming it (`Habit #3 (Gym) has an invalid reminder 24:0`).

## Import semantics

Habits are matched by **UUID**:

- **exists** → schedule-definition fields (name, question, description,
  category, colour, type, target, unit, frequency, reminder) are updated in
  place; entries/history, archive state and position are untouched;
- **missing** → a new habit is created at the end of the list.

The result toast reports `N created, M updated`. The same file can also be fed
through the regular **Import data** row; the file picker accepts `.json` once a
bundle is recognised by `GenericImporter`.

Export goes through the Android share sheet (`application/json`), written to
the app cache as `loop-schedules-<yyyyMMdd-HHmmss>.json`.

## Code map

| File | Role |
|---|---|
| `uhabits-core/.../core/io/ScheduleBundle.kt` | DTOs, codec, `Habit ↔ DTO` mapping |
| `uhabits-core/.../core/io/ScheduleBundleExporter.kt` | habits → bundle JSON |
| `uhabits-core/.../core/io/ScheduleBundleImporter.kt` | validation + UUID upsert, `ImportReport` |
| `uhabits-core/.../core/io/ScheduleBundleFileImporter.kt` | `AbstractImporter` adapter for the shared import flow |
| `uhabits-android/.../tasks/ExportSchedulesTask.kt` (+Factory) | share-sheet export task |
| `uhabits-android/.../activities/settings` + `res/xml/preferences.xml` + `res/values/strings.xml` | two Settings rows |
| `uhabits-core/src/commonTest/.../ScheduleBundleTest.kt` | 8 tests (round-trip, conflicts, validation, file adapter) |

No database migration: `Habit.uuid` and all schedule columns already exist.

## Building

Requirements: JDK 17, Android SDK with `platforms;android-36` and
`build-tools;35.0.0`, `local.properties` with `sdk.dir=...`.

```powershell
$env:JAVA_HOME = 'D:\apps\jdk17\jdk-17.0.21.1+2'
$env:ANDROID_HOME = 'D:\apps\android-sdk'
.\gradlew.bat :uhabits-core:jvmTest :uhabits-android:assembleDebug
adb install -r uhabits-android\build\outputs\apk\debug\uhabits-android-debug.apk
```

## Versioning policy

Bump `SCHEDULE_BUNDLE_VERSION` only together with a migration path in
`ScheduleBundleImporter` (read v1, upgrade, then apply). Readers always refuse
versions they do not know, they never guess.

## Syncing with upstream

Track `dev`; rebase `personal` onto it (`git fetch upstream && git rebase
upstream/dev`) rather than merging. All changes live in new files plus small
hooks in `GenericImporter`, `ListHabitsScreen`, `SettingsFragment`,
`preferences.xml`, `strings.xml` and `ViewExtensions.kt`.

## Licence

GPL-3.0, same as upstream. If this build is distributed, the modified source
must be available under the same licence.
