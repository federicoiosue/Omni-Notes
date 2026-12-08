# AGENTS.md

## Purpose and quick start

This is the durable local guide for agents and developers working on Omni Notes. It captures
architecture and constraints that are expensive to rediscover; it does not replace `README.md`
or `CONTRIBUTING.md`.

- Product: GPLv3 Android note-taking app with notes/checklists, attachments, tags, categories,
  reminders, widgets, geolocation, sketches, and note locking.
- Build shape: one Gradle module, `:omniNotes`; namespace and default application id are
  `it.feio.android.omninotes` (`settings.gradle`, `omniNotes/build.gradle`).
- Technical reference: https://deepwiki.com/federicoiosue/Omni-Notes/ (generated architecture and
  code documentation for the project).
- `develop` is the repository's default branch on GitHub. Always start work from it and use it as
  the default base for diffs, reviews, and change comparisons. Keep changes focused; leave
  commits/pushes to the user or the commit specialist.
- Features: develop on a dedicated branch from `develop`, never directly on `develop` (bug fixes may
  stay on `develop` as today). Every feature PR/commit must include a matching `[b]New![/b]`
  `<changelogtext>` entry in `omniNotes/src/main/res/raw/changelog.xml`; fixes also need a
  `[u]Fix[/u]` entry. Verify it appears there before considering the feature done. New user-visible
  labels must also be copied to the Crowdin master files in repo-root `assets/translations/`
  (`strings.xml`, `arrays.xml`), or community translators never see them.
- First commands to know:
  - Fast JVM tests: `./gradlew :omniNotes:testAlphaDebugUnitTest`
  - Compile every flavor: `./gradlew assembleFossDebug assemblePlayDebug assembleAlphaDebug assembleBetaDebug`
  - Full JVM tests: `./gradlew test`
- Read `CONTRIBUTING.md` before contributing: tests are mandatory, formatting must be limited to
  touched code, and SonarCloud rejects pull requests that increase technical debt.

## Architecture and source map

Main code lives under
`omniNotes/src/main/java/it/feio/android/omninotes/`.

- Application/UI: `OmniNotes` is the application class. `MainActivity` hosts the main notes flow;
  `ListFragment`, `DetailFragment`, and `NavigationDrawerFragment` are the central screens.
  Supporting screens include `SnoozeActivity`, `SettingsActivity`, `CategoryActivity`,
  `PasswordActivity`, `GalleryActivity`, and `SketchFragment`.
- Persistence: `db/DbHelper` owns the SQLite database (`omni-notes`). Schema creation and upgrades
  are SQL assets in `omniNotes/src/main/assets/sql/` (`create.sql`, `upgrade-<dbVersion>.sql`).
  `async/upgrade/UpgradeProcessor` runs versioned upgrade work. `DbHelper.DATABASE_VERSION` is
  independent of app `VERSION_CODE`; each upgrade file applies for `fileVersion` in
  `(oldVersion, DATABASE_VERSION]`. By convention the DB version tracks `VERSION_NAME` digits
  (`6.6.0` -> `660`). The newest SQL file can lag `DATABASE_VERSION` because processor-only bumps
  exist (e.g. 625 has no SQL file); name a release's schema-change file after that release's DB
  version.
- Note model: `models/Note` extends `BaseNote` from the external
  `com.github.federicoiosue:Omni-Notes-Commons` dependency. Core fields, getters/setters, and
  copy semantics therefore partly live outside this repository; inspect the dependency source
  before changing assumptions about them.
- Writes and background work: `async/notes/SaveNoteTask` persists notes, and `NoteProcessor`
  subclasses (`NoteProcessorTrash`, `NoteProcessorArchive`, `NoteProcessorDelete`,
  `NoteProcessorCategorize`) apply batch mutations. Legacy `AsyncTask` is still the norm.
- Events: greenrobot EventBus 2.4 (`async/bus/*Event`) connects background work to UI refreshes.
  Common events include `NotesUpdatedEvent`, `NotesDeletedEvent`, and category/navigation events.
- Reminders/platform surfaces: `receiver/AlarmReceiver` and `utils/ReminderHelper` handle alarms;
  `helpers/notifications` builds notifications; `utils/ShortcutHelper` manages launcher shortcuts;
  `widget` contains home-screen widget providers and RemoteViews code.
- Flavors: `play`, `foss`, `beta`, and `alpha` are in the `standard` dimension. Flavor-specific
  `utils/Constants.java` declarations extend shared `ConstantsBase`; flavor resources may also
  override strings, icons, and shortcuts. `foss` and `alpha` use application id suffixes.

## Note identity, persistence, and concurrency rules

Treat these as invariants when changing any note path:

1. `notes.creation` is the primary key and the note identity used by `DbHelper`; `Note#get_id()`
   is the model-side id. New notes may not have an id yet. Never assume a non-null id before save.
2. Fields declared only on `models/Note` (`passwordChecked`, `favorite`) are invisible to
   `BaseNote.isChanged`/`equals`/`toJSON`: JSON backup/restore silently omits them (known favorite
   limitation). Each such field needs a targeted `DbHelper` writer, inclusion in full-row
   insert/replace `VALUES` (`CONFLICT_REPLACE` resets omitted columns), and `NoteMerger`
   preservation of the DB value when editor and original agree. Append Parcel additions at the end
   of `Note` marshalling or queued reminder `PendingIntent`s break. Editor change detection needs
   an explicit `Note#isChanged` override (`super.isChanged || field diff`).
   Copy them in `SaveNoteTask` refresh paths (`copyPersistedState`/`refreshInput`), or a merged save
   leaves the editor snapshot stale and the next save silently reverts the external change (the shipped `favorite` bug).
3. Choose the `DbHelper` write shape deliberately:
   - `updateNote` is a transactional whole-row `CONFLICT_REPLACE`. Use it only with a complete,
     current note; a stale snapshot overwrites newer columns.
   - `updateNoteMerged(editor, original, updateLastModification)` reloads the row in a transaction
     and lets `NoteMerger` preserve externally changed metadata before writing. It returns null
     when the note was deleted; callers must abort every side effect.
   - `archiveNote`, `updateNoteReminder`, `updateNoteFavorite`, and `updateFiredReminderState` are
     targeted writers. Use them for metadata/reminder transitions; `updateNoteFavorite` and the
     reminder writers reject trashed/deleted rows, and `updateFiredReminderState` also checks the
     expected alarm.
4. Favorite semantics: favorite-first ordering is applied only by a private `getNotes` overload
   for `NOTES`, `CATEGORY`, `UNCATEGORIZED`, and `FAVORITES` lists. Public
   `getNotes(where, order)`, trash, archive, search, reminders, widgets, and backups keep legacy
   ordering. A favorite-only toggle is metadata: exclude it from `lastModificationUpdatedNeeded`.
5. `DetailFragment` keeps `noteOriginal`, `note`, and `noteTmp` as distinct snapshots. Advance
   `noteOriginal` and `note` only from the successful `onSaveFinished` result; a null result is an
   aborted save and must leave all baselines/editor state untouched. Build change-detection
   baselines from defensive copies (as `lastModificationUpdatedNeeded` does), never by mutating
   `note`. Mirror UI edits, save results, and instance-state bundles to the intended copy.
   Only an existing locked note awaiting verification is guarded: never copy uninitialized views
   into `noteTmp` or persist it, but still honor `goBack`/`goHome`. Password-verified, newly
   locked, and unlocked saves use the normal path.
6. Reminder `PendingIntent`s carry marshalled snapshots, so queued alarms can outlive their
   state. Reload by id, reject deleted/trashed notes and alarm-identity mismatches, then write
   conditionally. `AlarmReceiver` advances recurrence only after `updateFiredReminderState`
   succeeds. Preserve that order; never persist the whole stale parcel. Explicit snooze uses
   `SaveNoteTask.forSnooze()` so the requested alarm persists without advancing recurrence;
   post-fire Done/recurrence uses `forReminderUpdate`. Where practical, reminder tests should
   deliver the actual scheduled `PendingIntent`, not a hand-built approximation.
7. List trash/archive/categorize/favorite actions can be UI-first and deferred until
   `commitPending()`. Undo before commit is not the same operation as restoring an already
   committed trashed note. Favorite bulk actions follow the archive convention: optimistic UI
   first, DB write deferred to commit, and undo persists the pre-action state with no competing
   in-flight write; undo paths must register widget refresh explicitly like the commit path.
   Check both paths before changing side effects.
8. Diff old/current attachments by stable attachment id, not Java object identity; parcel copies
   differ. `SaveNoteTask` purges files only after successful database persistence; aborted merged
   saves must leave files untouched. A wrong old list can delete user files or leak them.
9. `Note` and `AttachmentAdapter` must retain the same backing attachment list. Clear/mutate it
   in place rather than assigning the model and adapter different lists, then call
   `notifyDataSetChanged()` and resize the grid.
10. A note mutation is rarely just a database write. Use the side-effect checklist below.

## Lifecycle side-effect checklist

For create, update, trash/restore, delete, merge, category change, reminder change, or lock change,
ask which of these must stay consistent:

- Reminder: schedule or cancel through `ReminderHelper`; trashed notes must not keep firing.
  Recurrence and snooze paths also need the current note state.
- Pinned notification: build text from current editor/UI state without advancing `note` or
  `noteOriginal`; actions reload DB state and use reminder-only writes. Cancel with
  `NotificationsHelper.cancel(String.valueOf(noteId), 0)` on trash/delete and when a save persists
  trashed state; the tag/id pair must match how it was shown.
- Launcher shortcut: remove it on trash/delete. On restore call `enableShortcut` (Oreo+ only, and
  only if the note still exists); pre-Oreo shortcuts are launcher-owned.
- Widgets: refresh exactly once after actual displayed-note changes. `SaveNoteTask` posts
  `NotesUpdatedEvent(notes, true)` and calls `notifyAppWidgets` directly only when
  `widgetDataChanged`; `UpdateWidgetsTask` skips `widgetRefreshHandled` events. Ordinary events
  default to false so the subscriber refreshes. Unchanged, reminder-only, and aborted saves must
  not refresh.
- Background-surface intents: widget/shortcut launches should pass note IDs and reload fresh DB
  rows rather than opening stale marshalled parcels.
- Attachments: keep current/old lists correct so DB rows and files are cleaned together.
- UI/EventBus: publish the appropriate `NotesUpdatedEvent`, `NotesDeletedEvent`, or related event
  after the mutation; do not assume the originating fragment is still attached.
- Persistence ordering: when an action is deferred, ensure side effects happen at commit time and
  are not duplicated by both the optimistic UI path and the persistence path.

## Navigation extension checklist

Adding a drawer item requires all of the following; missing one desynchronizes persisted
navigation state:

- A `Navigation` constant, with entries appended (never inserted, because `PREF_NAVIGATION`
  persists codes) to all four index-coupled arrays in `values/arrays.xml` and to every localized
  `navigation_list` array (42 locales) to keep index alignment.
- The `MainMenuTask.checkSkippableItem` count>0 rule and the `DynamicNavigationLookupTable`
  counter, or drawer show/hide lags `NotesUpdatedEvent`.
- The `getAllNotes` navigation switch.

Logical code and array index can diverge: `FAVORITES = 6` maps to array index 5 via
`getNavigationCode`.

## Coding conventions and minimal-diff expectations

- Java is dominant, with some Kotlin. Match the language and idiom of the file/feature; do not
  rewrite Java to Kotlin or declare a new preferred language.
- Use 2-space indentation and the project code style linked from `CONTRIBUTING.md`. Keep GPL headers
  on source files. Do not run whole-file or whole-project reformatting.
- UI uses ViewBinding. Existing code uses Lombok (`@UtilityClass`, generated accessors); follow
  local patterns rather than adding boilerplate or a new DI/framework layer.
- Background work uses legacy `AsyncTask` (including `THREAD_POOL_EXECUTOR`) and EventBus. There is
  no RxJava or coroutines architecture to extend. Do not introduce one casually.
- Use `LogDelegate` instead of raw `android.util.Log`. Use `BuildHelper` and existing API-level
  guards instead of ad hoc version checks.
- User-visible text belongs in resources. The app is heavily translated; do not hardcode strings.
- minSdk is 24; target/compile SDK is 36; Java source/target compatibility is 17. Do not use APIs
  newer than the minSdk without guards.
- Reuse existing helpers before adding abstractions or dependencies. Keep diffs limited to the
  behavior being changed; no drive-by refactors.
- Follow KISS by design: prefer the smallest, most obvious solution that fully solves the problem.
  Do not add complexity to fix a cosmetic or small problem: no reflection into library internals
  (e.g. `MenuBuilder.mPresenters`), no custom widget layouts to emulate framework rows, no global
  theme/style overrides with app-wide side effects, no extra abstraction layers. When the simple
  option has a UX trade-off, present the options and let the maintainer choose instead of picking
  the clever one.

## Testing pyramid and CI caveats

Push each regression to the lowest layer that can prove it:

1. JVM unit tests (`src/test`, JUnit4 + Mockito 5): preferred for extracted domain/decision logic.
   Reuse `BaseUnitTest` and `ResourceAwareTest`. Tests must be meaningful; do not add trivial
   wrapper/getter tests. `unitTests.returnDefaultValues = true` means unmocked `android.*` calls
   return defaults, so a green JVM test does not prove Android behavior.
2. Instrumentation/integration tests (`src/androidTest`): use for real SQLite, AlarmManager,
   NotificationManager, ShortcutManager, Parcelable, RemoteViews, files, and UI wiring.
   `BaseAndroidTestCase` prepares the database/preferences/permissions; `BaseEspressoTest` adds
   the main activity and Espresso helpers.
3. End-to-end Espresso: keep few and focused on critical user journeys. Do not test pure logic
   through the UI when a JVM or narrower integration test can prove it.

CI runs plain instrumentation `@Test` methods, but its `notAnnotation` filter excludes both
`androidx.test.filters.FlakyTest` and `androidx.test.filters.LargeTest`. Most existing Espresso
journeys are `@LargeTest`, so they are skipped by that CI invocation. CI instrumentation runs only
the `alphaDebug` flavor with coverage filtered by those annotations, so local full-suite counts
differ. Add non-Large integration coverage where practical, and never hide a regression
exclusively in an excluded test. Any new test without `@LargeTest`/`@FlakyTest` joins the API
26/33/36 matrix: verify it against older APIs or annotate deliberately. Every bug fix needs a
regression test tied to the broken behavior or issue.

`Note.isChanged` includes `lastModification`, so tests must model `lastModification` and
`updateLastModification` realistically; otherwise metadata-only edits can look like content
changes. Prefer narrow non-Large instrumentation tests for DB/editor/reminder/notification/widget
contracts. Do not claim launcher UI coverage when only helpers or system state were exercised.

Dialog-themed activities (`PasswordActivity`) plus injected `KEYCODE_HOME` do not background the
task below API 28: accept `PAUSED` on old APIs or use `UiDevice.pressHome`.

## UI changes

- Any change that alters what the user sees (layout, menu, styling, spacing, indicators,
  animations) MUST be verified visually on a running emulator/device and reported with BEFORE and
  AFTER screenshots.
- State the screenshot file paths in the report and attach them to the PR/MR description; a bare
  claim like "fixed the alignment" without images is not acceptable evidence.
- Take the BEFORE shot on the unmodified build (`HEAD`) and the AFTER shot on the modified build;
  when state matters (checked/unchecked, ON/OFF, empty/populated), capture both states.
- Measuring is not a substitute for the image, and the image does not replace measurement: give
  both (e.g. dumped view bounds) when the change is a pixel-level alignment.
- If no emulator/device is available, say so explicitly in the report and name the visual check
  that remains unverified; never imply a screenshot exists.

## Exact build and test commands

Use the Gradle wrapper from the repository root. JDK 21 matches CI; on this macOS machine:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
```

That path is local setup, not a universal requirement; JDK 21 is recommended, not an SDK minimum.

```bash
# Fast JVM tests for the alpha debug variant
./gradlew :omniNotes:testAlphaDebugUnitTest

# One test class (replace with the class you are working on)
./gradlew :omniNotes:testAlphaDebugUnitTest \
  --tests "it.feio.android.omninotes.utils.date.DateUtilsTest"

# All JVM unit-test tasks
./gradlew test

# Compile all flavors
./gradlew assembleFossDebug assemblePlayDebug assembleAlphaDebug assembleBetaDebug

# Instrumentation tests (requires a running emulator/device)
./gradlew :omniNotes:connectedAlphaDebugAndroidTest

# Same annotation filter used by CI (requires emulator/device)
./gradlew -Pandroid.testInstrumentationRunnerArguments.notAnnotation=androidx.test.filters.FlakyTest,androidx.test.filters.LargeTest \
  :omniNotes:connectedAlphaDebugAndroidTest

# Coverage: unit + instrumentation data, therefore also requires a device
./gradlew jacocoTestReport

# Lint is advisory because abortOnError is false
./gradlew :omniNotes:lintAlphaDebug
```

`README.md` mentions `./gradlew testAll`; that task does not exist. Do not use it.

## Environment and common pitfalls

- Toolchain: AGP 8.13.2, Gradle wrapper 8.14.6, Kotlin 2.4.21, configuration cache enabled.
  CI builds/tests on API 26, 33, and 36 with JDK 21. CodeQL uses JDK 17 and delombok.
- `omniNotes/gradle.properties` is a local, ignored override and may not exist on another machine.
  Root `gradle.properties` supplies safe defaults; never commit credentials or signing paths.
- Dependencies come partly from JitPack. Network/JitPack availability can block builds even when
  the code is correct; distinguish dependency-fetch failures from compilation/test failures.
- `local.properties` is machine-specific SDK configuration. Do not rewrite or commit it.
- Instrumentation tests need an emulator/device. Unit-test success alone says nothing about real
  SQLite, alarms, notifications, shortcuts, widgets, Parcelable behavior, or UI lifecycle.

## Bug-fix workflow

1. Reproduce against current `HEAD` before editing; confirm the failure is real and not a stale
   build, missing dependency, or local configuration problem.
2. Add the regression test at the lowest useful layer first. Where feasible, run it before the
   fix and confirm it fails for the intended reason.
3. Grep every caller of the code you will change. Check the note-copy, persistence, and side-effect
   invariants above, then make the smallest root-cause patch.
4. Run the focused test, then the relevant variant/unit suite and compilation. Run instrumentation
   coverage when the behavior touches Android-owned state.
5. Report exactly what ran and what did not. If no emulator was available, say so explicitly and
   name the instrumentation tests that remain unexecuted; never imply they passed.
6. Do not commit, tag, or push unless explicitly asked. When requested, use the mandatory commit
   convention below.

## Changelog

- `omniNotes/src/main/res/raw/changelog.xml` is the only changelog (no localized variants). Use one
  extremely short, non-technical end-user line per entry, ordered `[b]New![/b]` → `[i]Improved![/i]`
  → `[u]Fix[/u]`, with no issue numbers or final periods. Put entries in the version being prepared,
  creating its `<changelogversion changeDate="Mon D, YYYY" versionName=...>` block if missing.
- Merge fixes about the same feature/area into one `[u]Fix[/u]` line; test-only, CI and build work
  are not documented.

## Play Store release notes

`res/raw/changelog.xml` is the in-app changelog; the store release notes ("What's new") are a
separate, much shorter and strictly non-technical text, written per store locale. Do not confuse
the two.

- Content source is the `<changelogversion>` block of the version being released in
  `omniNotes/src/main/res/raw/changelog.xml`. Summarize it; never invent fixes.
- Two artifacts exist per release and are ALWAYS produced together, never one without the other:
  the English F-Droid changelog file in this repo and the Play Store notes per store locale.
- F-Droid changelog (in repo): `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`,
  English only, one file per release, simpler format: first line is the `versionName`, then one
  bullet per line, no blank lines, no closing "check the changelog" sentence and no trailing
  newline. The file name is `VERSION_CODE`, a sequential counter not derived from `VERSION_NAME`
  (6.5.1 -> 336, 6.5.2 -> 337, 6.6.0 -> 340). It carries the same entries as the Play Store
  notes, minus the closing line.
- Play Store notes are not versioned here: they are pasted in the Play Console, one text per
  locale (`en-GB`, `ar`, `de-DE`, ...), with the same entries plus the localized closing line.
  Keep the locale set of the previous release unless a change is explicitly requested.
- Hard limit: 500 characters per locale, newlines included. Aim for <= 470 so translations that
  expand (`de`, `ru`, `uk`) still fit; measure with `wc -m`, and shorten the translation that
  overflows instead of dropping a bullet.
- Wording must stay user-facing: no internal cause, no component or class name, no jargon. Users
  read "the app could close", never "exception in SaveNoteTask".
- One bullet may merge several fixes of the same area: a patch release carries more fixes than
  fit in 500 characters (6.5.2 has 11 `[u]Fix[/u]` lines and 6 bullets). Do not drop an area.
- Prefix markers, in the same order as the in-app changelog (`★` -> `☆` -> `✓`):
  - `★` a new feature or new capability;
  - `☆` an improvement that is not a bug fix and not major;
  - `✓` one or more bug fixes; a patch release in the semantic-versioning sense usually ships only
    these, as 6.5.2 does.
- Close the text with the localized "check the changelog" line, reused verbatim from the previous
  release's translation of that locale (`Check the changelog for more information!` in `en-GB`).

## Commit convention (only when explicitly requested)

- Exactly one GitHub issue per commit, with the issue in the subject scope: `fix(#123): short
  description`. Never bundle multiple issues.
- The lowercase `closes #123` trailer is for bug fixes only. Feature commits keep the issue in the
  scope (`feat(#161): ...`) and carry no closing trailer: the issue closes when the feature PR
  merges.
- Keep docs and other non-issue changes in separate commits; do not invent an issue reference.