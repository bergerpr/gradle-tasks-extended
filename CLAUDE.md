# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

"Gradle Tasks Extended" is an IntelliJ IDEA Ultimate plugin (no Marketplace distribution) that
adds a standalone ToolWindow for browsing/running Gradle tasks, with three view modes:

- `Default` — a rebuild of the IDE's original Gradle view: module level, a `Tasks` node per module,
  alphabetically sorted groups below it, except that the groups are a **folder tree** rather than flat
  rows (REQ-077). The module level is fixed in this mode, so the toolbar toggle is greyed out there.
- `Sort` — flat group rows carrying the full group path, alphabetical.
- `Nested` — the folder hierarchy built from slash-separated task groups (e.g. `docker/gui/react`),
  without a `Tasks` node and without a forced module level.

A separate toolbar toggle adds a **module level** on top of `Sort` and `Nested` (five combinations in
total, not a fourth mode), and any node can be hidden — per module, and per mode if wanted. In the folder tree, a folder
with no tasks of its own and exactly one child is compacted into one row (`docker/server/gui`) the way the
IDE's project view compacts middle packages — the config key stays the full path, so an entry for a
compacted-away intermediate node has no effect (REQ-004).

- **Knowledge base — start here for behavioral questions** ("what should happen when..."):
  `docs/requirements/` holds one small file per **implemented** requirement, `docs/decisions/` one per
  architectural decision, and `backlog/` (repo root, deliberately outside `docs/`) one per open item.
  Every file carries YAML frontmatter, so grep the frontmatter instead of reading the catalogue:
  `grep -l "kategorie: persistenz" docs/requirements/*.md`, `grep -rl "<file>.kt" docs/`,
  `grep -h "^titel:" backlog/*.md`. Field reference and further recipes: `docs/SCHEMA.md`.
  Everything under `docs/` describes the current state and is true; nothing there is aspirational.
- Verified platform APIs, root-caused bugs from manual test sessions, and every deliberate deviation from
  the original spec live in `docs/decisions/` — check there before re-investigating something that may
  already be diagnosed (`grep -rl "<file>.kt" docs/decisions/`).
- Releases go to GitHub: a `v<pluginVersion>` tag runs `.github/workflows/release.yml`, which attaches
  the ZIP and `updatePlugins.xml` (`generateUpdatePluginsXml`) to a release; the IDE gets updates from
  `.../releases/latest/download/updatePlugins.xml` as a custom plugin repository (REQ-051, ADR-028),
  which the plugin adds itself on first start, once per address (`UpdateRepositoryRegistration`,
  ADR-030 — the per-plugin update source API is `@ApiStatus.Internal`, the repository list is not).
- `docs/INSTALLATION.md` covers that and local "Install Plugin from Disk" installation (no Marketplace signing/
  publishing flow exists in this project).

## Commands

```bash
./gradlew buildPlugin   # build the plugin ZIP -> build/distributions/gradle-tasks-extended-<version>.zip
./gradlew test          # run unit tests (JUnit 5 via kotlin-test)
./gradlew runIde        # launch a sandbox IDE with the plugin installed (also: run-ide.bat)
./gradlew verifyPlugin  # IntelliJ Plugin Verifier over the built ZIP (~2 min, see below)
```

**`plugin.xml` is part of every feature change** — as are the two files in
`src/main/plugin-meta/`. What the IDE shows in Settings > Plugins comes from there, not from
`plugin.xml`: `description.html` is the *Overview* tab (text only — images there force the platform's
horizontal scrollbar on, which stops the pane from wrapping at all) and `change-notes.html` is *What's New*,
newest release first (REQ-086). A new or changed capability belongs in both texts — same for
actions, extension points and dependencies declared in `plugin.xml`. None of them are files that
only get touched when something breaks; treat them like the requirement files under `docs/`.

`verifyPlugin` runs against the platform the plugin is compiled against (`ides { current() }`);
which IDEs get checked is configured in `build.gradle.kts`, the verifier does not derive it from
`plugin.xml`. Two finding categories are known and deliberately do not fail the build — deprecated and
experimental usages, nearly all of them overrides Kotlin generates for `ToolWindowFactory`'s
Java default methods. Everything else fails, `INTERNAL_API_USAGES` included: the one internal
usage the verifier once found is gone (ADR-022).

Run a single test class/method the normal Gradle way, e.g.:
```bash
./gradlew test --tests "de.berger.gradletasksview.model.TaskTreeBuilderTest"
```

Toolchain: Kotlin, JVM target 25 (the target platform 2026.3 runs on Java 25), target platform
`IU` (IntelliJ IDEA Ultimate). Requires Gradle >= 9.0 (wrapper pinned to 9.9.4) because of
IntelliJ Platform Gradle Plugin 2.20.1.

### Dependency versions

**All external dependency and Gradle plugin versions live in `gradle/libs.versions.toml`** (Gradle
version catalog) — never hardcode a version in `build.gradle.kts`. This needs no extra plugin;
Gradle picks the file up by its path and exposes it as the typed `libs` accessor. Bumping the
target IDE therefore means editing `intellijIdea` in the catalog, not `gradle.properties`.

The `generateBuildInfo` task writes `build-info.properties` (version, plugin id, since-build,
target platform, git commit, build time, and the update repository address derived from
`pluginRepositoryUrl`) into the generated resources; the plugin's info dialog and the repository
registration (ADR-030) read it because every platform API for a plugin's own descriptor is
`@ApiStatus.Internal` (REQ-080). Its build timestamp is deliberately not a task input, so the jar
stays cacheable.

The project is licensed under Apache 2.0 (`LICENSE`, `NOTICE`, ADR-027). `generateLegalFiles`
copies both into the jar's `META-INF/` together with `THIRD-PARTY-NOTICES.txt`, generated from
`src/main/legal/` with the SnakeYAML version from the catalog. A new bundled library needs an
entry there.

`gradle.properties` keeps only what is not a dependency: `pluginGroup`, `pluginName`,
`pluginVersion`, `pluginSinceBuild`, the vendor fields, `pluginRepositoryUrl` (the GitHub repository;
the release workflow overrides it from `github.repository`), and `platformType` (`IU` — a product code,
not a version).

Two maintenance-only plugins keep the catalog current (neither affects the built plugin, and
neither runs as part of `build`/`buildPlugin`):

```bash
./gradlew dependencyUpdates                                              # report only
./gradlew versionCatalogUpdate --interactive --no-configuration-cache    # propose
./gradlew versionCatalogApplyUpdates                                     # apply proposals
```

`--no-configuration-cache` is required for the `versionCatalog*` tasks — they touch
`Task.project` at execution time, which the globally enabled configuration cache rejects.
`dependencyUpdates` is unaffected. The `keep { }` block in `build.gradle.kts` must stay:
`intellijIdea` is not referenced by any `[libraries]`/`[plugins]` entry, so without it
`versionCatalogUpdate` would delete that version as unused and break configuration.
`dependencyUpdates` cannot resolve `idea:idea:<version>` (the target IDE is not a regular Maven
artifact) — that report line is expected, and the IDE version is bumped by hand.

### No deprecated plugins, libraries, or APIs

Deprecated things must not be used — pick the current, non-deprecated variant instead. This
covers Gradle plugin IDs (`io.github.ben-manes.versions`, **not** the deprecated
`com.github.ben-manes.versions`), libraries, and IntelliJ Platform APIs. Since the project
targets only the newest IDE and needs no backward compatibility, there is never a reason to
stay on an outdated API.

Beware that the Kotlin compiler stays silent on IntelliJ's `@ApiStatus.Obsolete` markers, so a
clean compile is not proof. Verify against the platform jars — that is how
`com.intellij.openapi.actionSystem.DataProvider` was found and replaced with `UiDataProvider` /
`DataSink` in `GradleTasksTree`.

Two known, unavoidable exceptions, both third-party and disclosed rather than hidden:
`ToolWindowFactory.isApplicable` / `isDoNotActivateOnStart` appear in the compiled factory only
because Kotlin auto-generates overrides for a Java interface's default methods; and
`nl.littlerobots.version-catalog-update` internally calls the deprecated `Task.project` at
execution time (re-check before moving to Gradle 10). The project's own build script produces
zero deprecation warnings under `--warning-mode all`.

## Architecture

Source root: `src/main/kotlin/de/berger/gradletasksview/`

- `model/` — pure model logic, no platform dependencies: `GradleTaskDescriptor` (normalized task
  representation), `TaskTreeBuilder` (builds sorted groups / nested folder tree), `TaskTreeSorting`,
  `GradleTaskViewMode`, `NestedFolderNode`, `ModuleTreeNode` (Gradle project hierarchy), `NodeVisibility`
  (`hidden` precedence rules), `GradleTaskDataProvider` (reads already-imported Gradle
  project data — the only file here that touches the platform). Everything except the data provider is
  unit-testable without the IntelliJ platform test framework.
- `ui/` — the `JTree`, cell renderer, tree model builder, speed search wiring, and
  `GradleTaskViewRefresher` (owns rebuild-on-reimport + debouncing + initial-load retry logic).
- `toolwindow/` — `ToolWindowFactory`, the panel, and the `postStartupActivity` that eagerly creates the
  refresher service so it's listening even before the ToolWindow is shown.
- `actions/` — toolbar dropdown (mode switch), the three toolbar toggles (module grouping, show
  inherited tasks, show hidden),
  the two right-hand config buttons (the gear is a popup menu with `Configuration`, which opens
  `default.yaml`, and `Reload`, which re-reads both YAML files plus the `icons/` directory and rebuilds
  the tree — REQ-084; info opens the configuration help
  dialog whose text lives in `src/main/resources/help/configuration.html` — REQ-080),
  and context menu actions (copy name/path, hide/show, expand/collapse all).
  The run/debug/coverage entries are *not* ours: `GradleTaskRunActionGroup` pulls the platform's
  context actions from the executor extension list (REQ-079, ADR-022).
- `persistence/` — per-project persisted state: selected view mode via `PersistentStateComponent`;
  everything else (expand/collapse state, icons, node tooltips, hidden nodes, module grouping toggle) via the
  two-tier YAML system described below. `TaskViewConfigKey` addresses a node in that config — a sealed
  interface with `Module`, `Group` and `Task`, each optionally scoped to a module.
- `execution/` — `GradleTaskExecutor`, which runs tasks through a **temporary run configuration**
  (`createExternalSystemRunnerAndConfigurationSettings` → `RunManager.setTemporaryConfiguration` →
  `ExecutionUtil.runConfiguration`), never via a hand-rolled process/command-line invocation and no
  longer via `ExternalSystemUtil.runTask` — that path registers nothing with the `RunManager`, so the
  run never showed up in the header widget, and it knows runner ids for Run and Debug only, so
  coverage silently did nothing (ADR-022, superseding ADR-006).
- `util/` — path/tree helpers (`GradleTaskPathUtil`, `TreePathUtil`).

### Key invariants (see `docs/decisions/`)

- **No Gradle sync is ever triggered by this plugin.** Task data comes only from already-imported project
  data via `ProjectDataManager.getExternalProjectsData(...)` / `DataNode<ProjectData>` traversal
  (`ExternalSystemApiUtil.findAllRecursively` with `ProjectKeys.TASK`).
- **Threading:** all reads of project data (`ProjectDataManager`, `DataNode`) go through `readAction { }`;
  all tree model mutations happen on the EDT (`Dispatchers.EDT`). Use the coroutine-based
  `readAction`/`writeAction` top-level functions, not legacy `runReadAction`.
- **`stableId`** (`externalProjectPath::gradleProjectPath::taskName`) is the only reliable identity for
  selection preservation and persistence keys — never rely on visible names alone, since task names can
  collide across subprojects/composite builds.
- **Task names from the platform are not bare.** `TaskData.name` is the *qualified* path for
  submodule tasks (`:lib:printLibGui`), and bare in the root project and on inherited entries. The
  provider therefore reduces it (`bareTaskName`) — otherwise rows are labelled `:lib:printLibGui`
  and a task runs in the wrong place (ADR-024, was OPEN-010).
- **Inherited aggregate rows are kept, not dropped.** Every module node additionally carries its
  subprojects' tasks as **inherited** entries (`TaskData.isInherited`), one per name it does not
  define itself. They are the rows the IDE's own Gradle view shows by default
  (`ExternalProjectsViewState.showInheritedTasks` starts `true`), and in a build that applies its
  plugins centrally for all subprojects they are the *only* tasks on root level. The provider marks
  them (`GradleTaskDescriptor.inherited`), the renderer sets them in italics with an explaining
  tooltip, and the `Show Inherited Tasks` toolbar toggle plus `settings.showInheritedTasks` turn
  them off (REQ-088, ADR-025, superseding ADR-024's second rule). They are never a target for a
  `execute` reference.
- **Module identity comes from the parent node**, not from `TaskData`: `taskNode.getParent(ModuleData::class.java)`
  plus the `ModuleData.gradleIdentityPathOrNull` / `gradlePathOrNull` extensions in
  `org.jetbrains.plugins.gradle.util`. `ModuleData.getId()` is *not* the Gradle project path, and the
  non-nullable `gradlePath`/`gradleIdentityPath` accessors on `GradleModuleData` are deprecated. Tasks
  are executed with the **qualified** path (`:app:buildImage`) — a bare name runs the task in every
  matching project. See `docs/decisions/ADR-015-*.md`.
- **Refresh must be debounced, and the first one with data comes from the platform.** At project start
  the IDE loads the cached project data in its own startup activity without sending an import event,
  so a restored ToolWindow first shows nothing. `GradleTaskViewRefresher` rebuilds once
  `ExternalProjectsManager.runWhenInitialized` fires — the "data ready" signal the earlier retry loop
  (500ms/1s/2s/4s) assumed did not exist; that loop gave up after 7.5 s while loading took up to 9.3 s
  on a real install (ADR-029, superseding ADR-013). It also rebuilds on `onImportFailed`, not just
  `onImportFinished`, because the data storage already holds the new data before the import runs.
- No backward compatibility with older IntelliJ versions is required — use the current stable platform
  APIs (coroutines, IntelliJ Platform Gradle Plugin 2.x), not legacy equivalents.
- No Marketplace-related work (signing, product code, obfuscation) is in scope.

### YAML view config (REQ-070, REQ-071, REQ-075, REQ-076, REQ-092, ADR-003, ADR-020)

Two-tier, file-based config under `<Gradle root>/gradle/gradle_tasks_extended/`, covering the
expand/collapse state, per-node custom icons, node tooltips, hidden nodes, and the defaults for
module grouping and inherited tasks. `<Gradle root>` is the root directory of the **linked Gradle
build**, which is not necessarily the opened folder (a build in a subfolder of a plain directory gets
the config in that subfolder); `chooseConfigRoot` picks it from the linked project settings. Without a
linked build there is no config at all — nothing is read, created or written (REQ-092):
- `default.yaml` — team-wide default, created once if missing when the view is first built with a
  linked build (`ensureStarterConfig` → `TaskViewConfigYaml.createStarterIfMissing`), never overwritten
  if it already exists. Meant to be checked into version control.
- `custom.yaml` — personal overrides, written automatically on manual expand/collapse and by the module
  toggle; takes precedence over `default.yaml`. It records **only deviations**: an entry is written when
  it differs from what would apply without it, and disappears once it matches again. Cleared via the
  toolbar "Reset to Default" action, which therefore also resets the module toggle and personal
  hidden nodes.
- `icons/` — custom icon files that the YAML entries reference by file name.

The top level has exactly four fixed keys — `settings`, `groups`, `tasks`, `modules` — so nothing below
is recognised by convention. Crucially, group paths and task names have **separate namespaces**: `build`
is both a common Gradle group and a common task name, and a shared key would let `hidden` on the task
silently take the whole group with it (ADR-020, which supersedes ADR-014's flat key space). A node value
is either a bare boolean (short form, expand state only) or a mapping with `expanded`, `icon`,
`description`, `hidden` and `modes`:

```yaml
settings:
  showModules: true
  showInheritedTasks: false       # default is true, as in the original Gradle view

groups:                           # group/folder paths, apply in every module
  docker/gui: false               # short form: expand state only
  docker/gui/jsp:
    icon: smile.svg               # replaces the built-in folder icon
    description: GUI images       # tooltip of this node; without it there is none
  ci/nightly:                     # group nobody declared - exists through the node below
    tasks:                        # rows of this view, not Gradle tasks (REQ-085)
      Build all images:
        execute: ":app:buildImage"

tasks:                            # own namespace, keyed by task name
  printGroup-docker-server-gui:
    icon: smile.svg

modules:
  ":app":                         # the module node itself; root project is ":"
    expanded: false
    icon: app.svg
    groups:                       # only inside :app
      docker/gui/jsp:
        expanded: true
  ":legacy":
    hidden: true                  # hides the module and its submodules ...
    groups:
      docker/gui:
        hidden: false             # ... except this group path
  ":sandbox":
    modes:
      sort:
        hidden: true              # only in Sort mode
```

Expand state, icons, tooltips and visibility apply to **all three view modes** unless a `modes` entry says
otherwise — group paths (`Sort`) and folder paths (`Default`/`Nested`) share the same human-readable,
slash-separated key space via `GroupHeaderNodeData.groupPath` / `FolderNodeData.folder.fullPath`. The
`Tasks` node of the `Default` mode is the one exception: it is pure structure, has no key at all
(`configKeyOf` returns `null`), and follows its module's expand state (REQ-077).

Module keys stay **absolute** (`":app:core"` sits next to `":app"`, not inside it) even though the
*display* is nested — otherwise a sub-key inside a module block could not be told apart from a module
path.

Resolution per node **and field**: module-scoped before module-independent, mode-specific before
all-modes, `custom.yaml` before `default.yaml`, then the built-in default. Visibility (`hidden`) uses the
same order with one criterion in front — how precisely the entry names the node: task, then folders from
the inside out, then module. Only `hidden` is inherited along paths (a hidden folder takes its subtree);
`expanded`, `icon` and `description` are per node. `exclude`/`include` no longer exist — they were
folded into `hidden`, which also retired ADR-016's union rule, so a personal `hidden: false` can now
take back a team default (REQ-075, ADR-020).

A group entry's `tasks:` map holds **rows this view defines itself** (REQ-085, ADR-023): an
entry with `execute` becomes its own task node that runs the referenced Gradle task
(`":app:buildImage"` = that module, bare `"buildImage"` = every module that has it). Neither
the row name nor the group path has to exist beforehand — groups exist only because nodes carry
their path. Such a row is keyed by group path + name (`TaskViewConfigKey.VirtualTask`), never by
the executed task name, so `hidden` on that task removes only the original occurrence; the row
is hidden through its own entry, or with the group/module it sits in. `expandVirtualTasks` runs
on the **unfiltered** task list, before `filterHiddenTasks` — that ordering is what makes
"hidden at the original place, visible here" possible. Execution needs no special case:
`GradleTaskDescriptor.taskName`/`externalProjectPath` still point at the real task, only
`displayName`, `groupName` and `stableId` differ.

`description` is the tooltip of a module, group or folder node and the **only** source of one — without
an entry those nodes have no tooltip at all, and tasks ignore the field entirely (they keep showing their
Gradle description, REQ-015/REQ-082). It is the one field not read inside `modes`: the text says what a
node is, which does not change between view modes. The renderer therefore assigns `toolTipText` in
*every* branch, including `null` — `ColoredTreeCellRenderer` is a single reused component, so an unset
tooltip would otherwise linger from the previously drawn row.

Icon rules: the value is a file name relative to `gradle/gradle_tasks_extended/icons/`, loaded via
`IconLoader.findIcon(URL)`. A sibling `<name>_dark.<ext>` is preferred automatically under dark themes
(`JBColor.isBright()`) — unlike bundled classpath icons, file icons get no automatic variant lookup, so
the store does it. Paths escaping the icons directory are rejected, and a missing file logs a warning and
falls back to the built-in icon rather than rendering nothing. Hand edits apply as soon as the file is
saved, without Reload (REQ-091): the refresher listens to `VirtualFileManager.VFS_CHANGES`, maps paths
with `classifyConfigDirChange`, re-reads via `GradleTasksViewConfigStore.reloadIfChanged()` (timestamps)
and rebuilds only when the parsed **content** changed (`configGeneration`) or something in `icons/`
did. That content check is what stops a feedback loop — the plugin rewrites `custom.yaml` on every
expand/collapse, and a rebuild expands nodes.
`setExpanded` preserves an entry's `icon`, and `write` keeps icon-less entries (and group-less module
blocks) in the short boolean form.

### Plugin dependency gotcha

The base Gradle integration (`GradleConstants` etc., package `org.jetbrains.plugins.gradle.*`) currently
ships under plugin ID **`com.intellij.gradle`**, not `org.jetbrains.plugins.gradle` — that ID now belongs
only to the optional "Gradle for Java" sub-plugin. Both `build.gradle.kts` (`bundledPlugin(...)`) and
`plugin.xml` (`<depends>`) must reference `com.intellij.gradle`. See
`docs/decisions/ADR-002-*.md` for the full explanation if this ever needs re-verifying against a newer
platform version.

## Testing notes

### Manual sandbox runs (`./gradlew runIde`)

The multi-project fixture for manual testing lives **outside this repository**, at
`../gradle-tasks-extended-testproject` (see its `README.md`). It has a root project with its own
tasks, a nested subproject `:app:core`, deliberately colliding task names across modules, and
slash-separated group paths that overlap between modules. Open it once via File > Open in the
sandbox IDE — the sandbox remembers opened projects. Keeping it out of this repo keeps test
fixtures distinguishable from this project's own configuration, which matters once documentation
is generated from `docs/`.


The project-local **personal** config may be reset or deleted freely while testing — no need to back it
up and restore it around a sandbox run; just mention the change in the result. That covers
`.idea/gradleTasksView.xml` (the persisted view mode, which has to be changed anyway to verify all three
modes) and `gradle/gradle_tasks_extended/custom.yaml` (personal expand/collapse overrides, rewritten on
the next manual expand). Backing them up is not even reliable: a running sandbox IDE rewrites or removes
`.idea/gradleTasksView.xml` on exit. Excluded is `gradle/gradle_tasks_extended/default.yaml` — the
team-wide, version-controlled default the plugin never overwrites.

A still-running sandbox IDE keeps `snakeyaml-2.7.jar` locked inside the sandbox `plugins/` directory,
which makes `prepareSandbox` — and with it `buildPlugin` and `runIde` — fail with a copy error. Kill the
previous sandbox process before rebuilding.

Every refresh logs its trigger and task count at debug level (ADR-029). To see that in a sandbox, put
`{"categories":[{"category":"#de.berger.gradletasksview","level":"DEBUG"}]}` into the CDATA of
`.intellijPlatform/sandbox/gradle-tasks-extended/IU-<version>/config_runIde/options/log-categories.xml`;
the output lands in `log_runIde/idea.log`. Bumping `intellijIdea` creates a fresh `IU-<version>`
sandbox: copying `config_runIde` from the previous one keeps the trusted test project and the tool window
layout, and copying `system_runIde/projects/<project>.<hash>/external_build_system` keeps the cached
Gradle data — without it the first start syncs instead of exercising the cached-startup path.

- Existing tests in `src/test/kotlin/` are pure model-logic unit tests (JUnit 5 / kotlin-test), with no
  IntelliJ Platform test framework dependency — deliberately, since `testFramework(TestFrameworkType.Platform)`
  pulls in a JUnit5 launcher listener that requires a prepared sandbox to work at all.
- Integration tests using `BasePlatformTestCase` (mocking a `DataNode` tree instead of a real Gradle sync)
  are planned but not yet implemented (see `README.md` "Offene Punkte"); if added, put them in a separate
  source set with `testFramework(Platform)` enabled so the fast unit tests stay independent of it.
