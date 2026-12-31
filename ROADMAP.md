# Roadmap — personal Loop Habit Tracker fork

Updated 31 Dec 2026 · branch `personal` · version `0.1.0-fork`

This is a **fork of [iSoron/uhabits](https://github.com/iSoron/uhabits)**
(GPL-3.0). The fork's single purpose is a **versioned JSON schedule bundle**
export/import system. Everything below is future work; the shipped state is
described at the top so the roadmap can be read cold.

---

## Where the repo stands

Shipped in `0.1.0-fork` and verified on a Redmi Note 9 Pro Max:

- `ScheduleBundle.kt` DTOs + codec + mapping, `ScheduleBundleExporter`,
  `ScheduleBundleImporter` (UUID upsert, all-or-nothing validation),
  `ScheduleBundleFileImporter` registered in `GenericImporter`.
- Android: `ExportSchedulesTask(+Factory)`, Settings rows
  *Export schedules* / *Import schedules*, share sheet (`application/json`),
  import toast `N created, M updated`.
- Format: `loop-schedule-bundle` **v1**; unknown fields ignored, BOM tolerated,
  `numerator: 0` rejected (crashes `Habit.recompute()`), `n >= d` normalises to
  `1/1`, `days: 0` → no reminder.
- Tests: `ScheduleBundleTest` (9) + `ScheduleBundleKitchenSinkTest` (19) on the
  `assets/test/all-types.json` fixture. Core suite 61 suites / 327 tests.
- No DB migration; `Habit.uuid` already existed upstream.

The fork currently touches upstream files in exactly nine places:
`GenericImporter.kt`, `ImportDataTask.kt`, `ListHabitsScreen.kt`,
`SettingsFragment.kt`, `preferences.xml`, `strings.xml`, `ViewExtensions.kt`,
`gradle/libs.versions.toml`, `uhabits-core/build.gradle.kts`. Every roadmap
item should keep that list as short as it is now.

## Guiding principles

1. **Stay rebasable.** New behaviour in new files; upstream files only grow
   the smallest possible hooks. Rebase onto `upstream/dev`, never merge.
2. **No schema migration** unless a feature is impossible without it.
3. **Tests first** in `commonTest` — they run on JVM (`:uhabits-core:jvmTest`).
4. **One format, versioned.** Readers refuse what they do not understand;
   a bump always ships with a migration function.
5. **GPL-3.0.** Any distributed build keeps source available under the same
   licence.
6. **Personal build, upstream credits.** README keeps the fork notice and
   attribution intact.

---

## Phase 1 — `0.1.1` hardening (next; mostly small, S)

Goal: the feature fails loudly and never surprises the user.

| # | Item | Files | Acceptance |
|---|---|---|---|
| 1.1 | **Show the real import error.** `ImportDataTask` currently collapses a `ScheduleBundleException` into `FAILED` and the UI shows "could not import". Carry the message through the listener; show it in the toast. | `ImportDataTask.kt`, `ListHabitsScreen.kt` | Importing a bundle with `hour: 24` shows `Habit #1 (X) has an invalid reminder 24:0`; a non-bundle still shows the generic message |
| 1.2 | **Empty-export guard.** No habits → show "No habits to export" instead of sharing a 0-habit bundle. | `ExportSchedulesTask.kt`, `strings.xml` | Export with empty list shows the toast and no share sheet |
| 1.3 | **Selective export.** Export only the selected habits (list selection menu → *Share schedules*) plus all-habits from Settings. | `ListHabitsScreen.kt`, exporter (already takes `List<Habit>`) | With 2 of 5 selected the bundle has those 2, same UUIDs |
| 1.4 | **Per-habit share.** *Share schedule* in the habit's *Show habit* menu. | `ShowHabitMenu.kt`, `ShowHabitActivity.kt` | Single-habit bundle opens the share sheet |
| 1.5 | **Deterministic `exportedAt`.** Exporter takes an ISO timestamp argument; wrap the clock call so tests pin the time. | `ScheduleBundleExporter.kt`, `ExportSchedulesTask.kt` | Export test asserts exact `exportedAt` |
| 1.6 | **`ImportReport.total`** helper + tests that `lastReport` resets on failure. | `ScheduleBundleFileImporter.kt`, tests | Failing import leaves `lastReport == null` |
| 1.7 | **Lint gate.** Run `ktlintCheck`; fix or suppress findings in new files only; add a minimal `.editorconfig` if needed. | build files | `:uhabits-core:ktlintCheck` green on the fork's files |
| 1.8 | **CI.** `.github/workflows/ci.yml`: JDK 17, Gradle cache, `:uhabits-core:jvmTest`, `:uhabits-android:assembleDebug` on push/PR. | `.github/workflows/ci.yml` | A push runs the workflow green |

## Phase 2 — `0.2.0` bundle v2 (medium, M–L)

Goal: a bundle that is a *complete* habit backup, not only a schedule.

| # | Item | Notes / acceptance |
|---|---|---|
| 2.1 | **`version: 2` with optional `entries`** per habit: `{ "date": "YYYY-MM-DD", "value": int, "notes": string }`. Value uses Loop's own encoding (0 unknown, 2 yes-manual, 1 no-auto, …) so it is loss-free. | Old v1 readers must refuse v2 (`version > 1`) — already the code path. New reader migrates v1 → v2 (`entries: []`) before applying. |
| 2.2 | **`ScheduleBundleImporter.migrate(bundle)`** as a pure function + tests: v1 → v2 is identity for the schedule part; unknown future version still refused. | `migrate` is the only place version arithmetic lives |
| 2.3 | **Entry upsert rules.** Entries are matched by date; imported entries overwrite, new dates append, unknown dates leave existing untouched. Never deletes. | Covered by a round-trip test on a habit with 3 checkmarks |
| 2.4 | **Import preview (dry run).** `plan(text): ImportPlan` returning per-habit `(uuid, name, action: CREATE/UPDATE/UNCHANGED)`. UI dialog lists them with a count and a confirm button. | No DB write until confirm |
| 2.5 | **Conflict strategy flag.** Optional override on import: `uuid-update` (default), `name-match` (update by name when UUID unknown), `always-create`. Not part of the file; a UI choice. | One importer test per mode |
| 2.6 | **Readable weekdays.** Export adds informational `weekdays: ["mon", …]` next to the canonical `days` bitmask; import ignores it. | Round-trip test keeps `days` authoritative |
| 2.7 | **Colour fallback.** If `color.index` is out of range and `hex` is present, snap to the nearest palette colour instead of refusing. (Refuse only when neither is usable.) | Test: index 99 + `#009688` → index 8 |
| 2.8 | **Format docs** — `docs/schedule-bundle-v2.md` with the schema, examples, migration rules. | README links to it |

## Phase 3 — `0.3.0` interoperability (medium, M)

Goal: schedules usable outside the phone.

| # | Item | Notes |
|---|---|---|
| 3.1 | **JVM CLI** `tools/schedule-cli` — `export <uhabits.db> [out.json]`, `import <bundle.json> <uhabits.db>`, `validate <bundle.json>`. Reuses the core classes (`ScheduleBundleImporter`, `ScheduleBundleExporter`) through a `SQLModelFactory`/`SQLiteHabitList`, so the CLI and the app cannot diverge. | Run with `Application` plugin; no Android dependency |
| 3.2 | **Validate-only mode** in the CLI: exit code 0/1, prints the first `ScheduleBundleException`. | Useful in a pre-commit hook |
| 3.3 | **CSV ↔ bundle** bridge: document/implement converting Loop's CSV export (scores/checkmarks, no schedule) — out of scope unless needed; the bundle is not a score export. | Decision point, not a promise |
| 3.4 | **Template library** — a `templates/` folder in this repo with curated bundles (e.g. `morning-routine.json`, `study-plan.json`); import via the same picker. | Content only, no code |

## Phase 4 — upstream & maintenance (ongoing, S each)

| # | Item | Notes |
|---|---|---|
| 4.1 | **Monthly upstream rebase** — `git fetch upstream && git rebase upstream/dev`; rebuild, rerun tests, bump `LC` notes. | Conflict checklist lives here in `docs/`: 9 hook files listed above |
| 4.2 | **Offer the feature upstream.** Once 0.1.1 is green and CI is in place, open a PR to `iSoron/uhabits` with `ScheduleBundle*` + tests only (no personal Android strings). If merged, this fork drops back to tracking upstream. | Keep commits atomic; link the format doc |
| 4.3 | **Release tags** `v0.1.0-fork`, `v0.1.1-fork`, … with a `CHANGELOG-fork.md` entry per tag. GitHub Releases carry the debug APK optionally (self-signed caveat documented). | |
| 4.4 | **Issue labels** on the new repo: `enhancement`, `format-v2`, `upstream-sync`, `device-test`. | |
| 4.5 | **Device test matrix**: MIUI (current device) + stock Android emulator (API 36) for each release — especially share sheet and SAF picker, which are OEM-dependent. | |

## Non-goals

- Cloud sync, accounts, multi-device merge (UUID conflict = last import wins).
- Changing Loop's SQLite schema or writing a competing DB format.
- Re-implementing Loop's CSV score export (it stays what it is).
- Becoming a general habit-template shop beyond Phase 3.4.

---

## Suggested sequence & checkpoints

1. **Checkpoint A — `0.1.1`** (items 1.1–1.8): loud errors, selective export,
   lint, CI. Exit: CI green; error toast verified on device.
2. **Checkpoint B — `0.2.0`** (2.1–2.8): v2 with entries + migration +
   preview/dry-run. Exit: v1 bundles still import unchanged; round-trip of a
   habit with history preserves every entry.
3. **Checkpoint C — `0.3.0`** (3.1–3.4): CLI + template library. Exit: CLI round
   trips a real `.db`; `validate` catches the bad fixture.
4. **Ongoing** (Phase 4): rebase, upstream PR, tags.

Effort key: **S** ≤ half a day, **M** ~1–2 days, **L** > 2 days.

## Priority backlog (flat view)

| Pri | Item | Effort | Area |
|---|---|---|---|
| P1 | 1.1 real import error toast | S | UX |
| P1 | 1.2 empty export guard | S | UX |
| P1 | 1.8 CI workflow | S | infra |
| P1 | 4.1 upstream rebase cadence | S | upkeep |
| P2 | 1.3 selective export | S | UX |
| P2 | 1.4 per-habit share | S | UX |
| P2 | 1.5 deterministic `exportedAt` | S | core |
| P2 | 1.6 report reset tests | S | tests |
| P2 | 1.7 ktlint gate | S | infra |
| P2 | 4.2 upstream PR | M | upkeep |
| P3 | 2.1–2.3 v2 entries + migration | M | format |
| P3 | 2.4–2.5 preview dialog + strategy flag | M | UX |
| P3 | 3.1–3.2 JVM CLI | M | interop |
| P3 | 2.6–2.8 readable weekdays, colour fallback, docs | S | format |
| P3 | 3.4 template library | S | content |
| P3 | 4.3–4.5 tags, labels, device matrix | S | release |
