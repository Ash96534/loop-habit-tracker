# Loop Habit Tracker — personal fork with schedule import/export

> **This is a fork of [iSoron/uhabits](https://github.com/iSoron/uhabits)** by
> Álinson Santos Xavier, released under the GPL-3.0 licence. All original code,
> design and credit belong to the upstream project and its contributors.
> This fork adds one feature: **versioned JSON export/import of habit
> schedules**.

Loop helps you create and maintain good habits, with graphs and statistics
that show how your habits improved over time. It is free, ad-free and open
source.

---

## What this fork adds

A **schedule bundle** is a single `.json` file describing the *schedule
definition* of habits: name, question, description, category, colour, type
(yes/no or numerical), target and unit, frequency, reminder, archive flag.
It never contains history (entries, checkmarks, scores).

- **Export**: *Settings → Backup → Export schedules* → writes
  `loop-schedules-<yyyyMMdd-HHmmss>.json` to the app cache and opens the Android
  share sheet (`application/json`).
- **Import**: *Settings → Backup → Import schedules* → pick a `.json` bundle;
  the same file is also accepted by the regular *Import data* picker.
- **Result toast**: `N created, M updated`.
- Matching is by **UUID**:
  - habit UUID already exists → its schedule fields are updated **in place**;
    history, archive state and position are untouched, and no duplicate is made;
  - UUID unknown → a new habit is appended at the end of the list.
- Validation is **all-or-nothing**: if any entry is invalid the whole bundle is
  rejected with a message naming the entry (`Habit #3 (Gym) has an invalid
  reminder 24:0`), and the habit list is left untouched.

### Bundle format (version 1)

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

Rules enforced on import:

| Field | Rule |
|---|---|
| `format` | must be `loop-schedule-bundle` |
| `version` | `1`; a newer version is refused with a clear message, never skipped |
| `uuid` | required, unique within the bundle |
| `name` | required, non-empty |
| `frequency` | `1 ≤ numerator ≤ denominator`; `numerator == denominator` normalises to `1/1` (daily); `numerator: 0` is rejected because a never-due habit cannot be scheduled |
| `reminder` | nullable; `hour 0..23`, `minute 0..59`, `days` bitmask `0..127`; `days: 0` → no reminder |
| `color.index` | `0..19`; authoritative on import. `hex` is informational only |
| `type` | `yes_no` or `numerical` |
| `target.type` | `at_least` or `at_most`; `value ≥ 0` |
| unknown fields | ignored (forward compatible) |
| UTF-8 BOM | tolerated (files re-saved by Windows editors) |
| `exportedAt` | informational only |

Every variant was exercised in a "kitchen-sink" bundle on a real device
(13 habits after import): daily / 3-of-7 / 1-of-7 / 2-of-3 / 7-of-7
normalisation, yes-no and numerical habits with at-least and at-most targets,
weekday and weekend reminder masks, a zero-day reminder, an archived habit,
unicode text, unknown fields. Importing a bundle whose name matches an existing
habit but whose UUID differs creates a new habit — names are not identity.

---

## Project layout

| Path | Role |
|---|---|
| `uhabits-core/.../core/io/ScheduleBundle.kt` | DTOs, JSON codec, `Habit ↔ DTO` mapping |
| `uhabits-core/.../core/io/ScheduleBundleExporter.kt` | habit list → bundle JSON |
| `uhabits-core/.../core/io/ScheduleBundleImporter.kt` | validation, UUID upsert, `ImportReport` |
| `uhabits-core/.../core/io/ScheduleBundleFileImporter.kt` | `AbstractImporter` adapter + `lastReport` |
| `uhabits-core/.../core/io/GenericImporter.kt` | now also routes `.json` bundles |
| `uhabits-core/assets/test/all-types.json` | kitchen-sink regression fixture |
| `uhabits-core/src/commonTest/.../ScheduleBundleTest.kt` | core behaviour tests |
| `uhabits-core/src/commonTest/.../ScheduleBundleKitchenSinkTest.kt` | fixture-driven matrix (19 tests) |
| `uhabits-android/.../tasks/ExportSchedulesTask.kt` (+Factory) | share-sheet export task |
| `uhabits-android/.../activities/habits/list/ListHabitsScreen.kt` | export action, import summary toast |
| `uhabits-android/.../activities/settings/SettingsFragment.kt` | Settings rows |
| `uhabits-android/src/main/res/xml/preferences.xml` | `exportSchedules`, `importSchedules` |
| `uhabits-android/src/main/res/values/strings.xml` | new strings |

No database migration: `Habit.uuid` and all schedule columns already exist in
the upstream schema.

### Testing

```powershell
.\gradlew.bat :uhabits-core:jvmTest
```

Core suite: 61 suites / 327 tests, 0 failures (299 upstream baseline tests plus
the schedule-bundle tests). On-device verification was done on a Redmi Note 9
Pro Max (Android 11, MIUI): create a habit → export → share sheet → re-import
via the picker → same row, same UUID, values updated, no duplicate.

### Building

Requirements: JDK 17, Android SDK with `platforms;android-36` and
`build-tools;35.0.0`, and `local.properties` containing `sdk.dir=...`.

```powershell
$env:JAVA_HOME = 'D:\apps\jdk17\jdk-17.0.21.1+2'
$env:ANDROID_HOME = 'D:\apps\android-sdk'
.\gradlew.bat :uhabits-core:jvmTest :uhabits-android:assembleDebug
adb install -r uhabits-android\build\outputs\apk\debug\uhabits-android-debug.apk
```

A personal build is self-signed and cannot update over the Play Store install.
To migrate once: export a full DB backup from the official app and import it
through *Import data* in this build.

### Versioning and upstream sync

Bump `SCHEDULE_BUNDLE_VERSION` only together with a migration path in
`ScheduleBundleImporter` (read v1, upgrade, then apply). Readers refuse
versions they do not understand.

The fork tracks upstream `dev`; rebase this branch onto it rather than merging.
All changes live in new files plus small hooks in `GenericImporter`,
`ListHabitsScreen`, `SettingsFragment`, `preferences.xml`, `strings.xml`,
`ViewExtensions.kt`, `ImportDataTask.kt` and the Gradle version catalog.

---

## Licence and credits

GPL-3.0, same as upstream ([LICENSE.txt](LICENSE.txt)). If this build is
distributed, the modified source must be available under the same licence.
Loop Habit Tracker is © Álinson Santos Xavier and contributors —
see [NOTICE.md](NOTICE.md). The schedule-bundle feature is an unofficial
addition and is not endorsed by the upstream project.
