# Mandorla – Design

A cross-platform, keyboard-first, dual-panel ("orthodox"/commander-style) file manager in the tradition of Norton Commander, Total Commander and Midnight Commander. Java 25 (LTS), JavaFX, multi-module Maven.

Visual design: see `UI-DESIGN.md`.

The name: a mandorla is the overlap of two circles. Two panels, source and target, are the heart of the app.

## 1. Principles

1. **Two panels, always.** One panel is active, the other is the implicit target of copy/move. Every operation is designed around source → target.
2. **Keyboard first.** Every action is reachable without a mouse; the classic function-key bar (F3 View, F4 Edit, F5 Copy, F6 Move, F7 Mkdir, F8 Delete) is the default keymap, with modern aliases (`Mod+C`/`Mod+V` = F5, `Mod+X` = F6) where `Mod` is Ctrl, Windows key or Command.
3. **Never block the UI.** All I/O is off the FX thread; operations are queued, observable and cancellable.
4. **Safe by default.** Confirmations, conflict resolution, trash instead of delete, undo where possible.
5. **Everything is a command.** Menus, key bar, palette and keymap all derive from one command registry.

## 2. Features by milestone

| Milestone | Features |
|---|---|
| M1 Panels | Two panels, details list, Tab to switch, active/inactive styling, path bar, drive/root selector, sort, hidden toggle, Enter to open, Backspace to go up, history |
| M2 Operations | F5 copy, F6 move/rename, F7 mkdir, F8 delete (to trash), Shift+F4 new file, operation queue with progress/cancel, conflict dialog (overwrite/skip/rename/all), Ins/Space selection, `+`/`-`/`*` pattern selection |
| M3 Commander core | **Folder trees** (one beside each panel, see 3.6), quick filter (type-ahead), Ctrl+D bookmarks/hotlist, F3 internal viewer (text/hex/image), F4 edit in external editor, panel swap (Ctrl+U), mirror (Alt+O), same-path (Alt+Shift+O), command line below panels |
| M4 Compare & Sync | Compare directories (highlight differing/unique entries in both panels), synchronize dialog, file compare by content/hash, multi-rename tool |
| M5 Search & VFS | Find files (name/content/regex, results as a panel), archive browsing as virtual folders (zip/tar/7z), checksum tools, folder size calculation, tabs per panel |
| M6 Polish | Themes, configurable keymap and columns, settings UI, drag and drop with the OS, jlink/jpackage installers |

Later: SFTP/FTP/SMB providers, plugin API, Quick View panel (preview in the opposite panel, Ctrl+Q).

## 3. Architecture

One-way dependencies: `app → ui → core ← platform`. Core has no JavaFX.

```
mandorla-parent (pom)
├── mandorla-core       VFS, operations engine, commands, settings (no JavaFX, no OS code)
├── mandorla-platform   OS integration SPI + implementations (trash, icons, open, roots, clipboard)
├── mandorla-vfs-archive  Archive support beyond the JDK's zip (tar/7z) as NIO `FileSystemProvider`s
├── mandorla-ui         JavaFX panels, key bar, dialogs, viewer, CSS
└── mandorla-app        main(), wiring, jlink/jpackage
```

### 3.1 core
- **VFS**: built on the JDK's `java.nio.file.FileSystem`/`Path`/`FileSystemProvider`, which already is a pluggable virtual file system (the JDK ships a zip provider; `jimfs` used in tests is one; SFTP and other libraries ship NIO providers). We do not define a second provider abstraction. A panel's location is simply a `Path`, so "inside an archive" needs no special type. Core adds only what NIO lacks:
  - `FsEntry`: immutable record snapshot of one directory entry (name, kind, size, modified, attributes, hidden, symlink target) read once per listing, so sorting and rendering never touch the disk again.
  - A small `PathPolicy` (case sensitivity, reserved names, long paths, symlinks/junctions).
  - Capability checks per file system (can it watch, trash, set permissions), so features degrade instead of throwing.
  - To verify during M1/M5: attribute, permission and watch-service behavior of non-local NIO providers. If a provider proves too limited, a thin adapter is added then, not up front.
- **DirectoryService**: batched, cancellable listing; watcher with debounce/coalescing; emits add/remove/change events.
- **OperationEngine**
  - `Operation` = Copy | Move | Delete | Mkdir | Rename | Attributes, planned into steps (source → target), so progress totals are known up front.
  - Runs on virtual threads; supports cancel, pause, background queue, conflict policy (ask/skip/overwrite/rename/overwrite-older), and cross-provider copy (archive → disk, etc.).
  - Journal of completed steps for undo of move/rename/trash. Each reversible step is an `UndoStep` (do not call these "commands"; see below).
- **Panel model** (in core, toolkit-free): `PanelState` holds location, history, entries, selection, sort, filter, view mode. It exposes changes through core's own small listener API (`PanelListener`, or `java.util.concurrent.Flow` if backpressure proves useful), not JavaFX properties. The `ui` module adapts it to JavaFX properties/observable lists in one place (`PanelViewModel`). Core therefore has no dependency on any JavaFX module (including `javafx.base`) and tests need no toolkit. Commands operate on `(activePanel, inactivePanel)`.
- **CommandRegistry**: `Command(id, title, bindings, enabledWhen, action)` is a user-invokable action (F5, `Mod+C`, palette entry). Contexts: panel, viewer, dialog. Naming rule: `Command` = something the user triggers; `UndoStep` = a reversible unit recorded by the operation engine. A command may produce operations, which produce undo steps.
- **Compare/Sync**: `DirDiff` produces per-entry status (only-left, only-right, newer-left, newer-right, equal, different) used by both panel highlighting and the sync dialog.
- **Settings**: JSON in the OS config dir (keymap, columns, bookmarks, theme, external editor, associations). The file carries a `schemaVersion` from day one, with a migration step per version, because it is user data and costly to change later.

### 3.2 platform (one interface per OS-specific service, implementations chosen at startup, portable fallbacks)
- `TrashService` (Recycle Bin / macOS Trash / freedesktop), `IconProvider`, `RootsProvider` (drives, home, common folders), `OpenService` (default app, open with, reveal), `ClipboardBridge`, `ShellExecutor` (command line below panels).
- Native calls via the Panama FFM API (final in Java 22+, no preview flag on 25).

### 3.3 ui
MVVM; controllers hold no logic.
- `MainWindow`: menu bar, `PanelPair` (SplitPane), command line, `KeyBar` (F1–F10 buttons showing current bindings, modifier-aware), status bar, `OperationsDock`. Layout of the work area, left to right: **left tree | left panel | right panel | right tree** (see 3.6).
- `PanelView`: path bar + optional tabs + `FileTableView` + footer (selection count/size, free space). Active panel has a distinct focus style.
- `FileTableView`: virtualized `TableView`, incremental loading, lazy cached icons, custom row factory for selection/diff colors, type-ahead quick filter.
- Dialogs: copy/move target, conflict resolution, progress, multi-rename, sync, find, bookmarks, settings.
- `ViewerWindow` (F3): text with encodings, hex, image; large files via memory-mapped paging.
- `FxExecutor` helper: single place for background → FX thread handoff.

### 3.4 Keymap (defaults)
**Modifier model.** Bindings are written with a logical `Mod` modifier, not a physical key. `Mod` matches **Ctrl, the Windows key, or macOS Command** on every OS, so `Mod+C` fires on Ctrl+C, Win+C and Cmd+C alike. In JavaFX this is a custom matcher over `KeyEvent` (`isControlDown() || isMetaDown()`), since `KeyCombination.SHORTCUT_DOWN` only covers one of them per platform. Users can restrict `Mod` in settings if a key conflicts with the OS.

Caveat: Windows reserves many Win+key combos (Win+C, Win+V, Win+D, Win+R, Win+E and others), and macOS reserves some Cmd combos (Cmd+Q, Cmd+H, Cmd+Tab). The OS may consume these before the app sees them, so Ctrl stays the dependable variant on Windows. A key-binding test should report which combos the app actually received.

**Clipboard-style keys map straight onto the commander operations:**

| Keys | Runs | Same as |
|---|---|---|
| `Mod+C` | Copy selection to the other panel | F5 |
| `Mod+V` | Copy selection to the other panel | F5 |
| `Mod+X` | Move selection to the other panel | F6 |

All three are aliases of the F5/F6 commands (same dialog, queue and conflict handling), not a separate clipboard model. When a text control has focus (path bar, command line, rename field, dialogs, quick filter), `Mod+C/V/X` keep their normal text-clipboard behavior; the command binding only applies when a panel has focus. Pasting files from the OS clipboard (from another file manager) is a later `ClipboardBridge` feature and would use `Mod+V` when the OS clipboard holds files.

**Defaults**
Tab switch panel · Enter open · Backspace up · Ins/Space select · `+`/`-`/`*` select by pattern/invert · F3 view · F4 edit · F5 or `Mod+C`/`Mod+V` copy · F6 or `Mod+X` move · F7 mkdir · F8 delete · Alt+F1/F2 drive list per panel · `Mod+R` refresh · `Mod+U` swap panels · Alt+O mirror · `Mod+Q` quick view · `Mod+D` hotlist · `Mod+Shift+P` command palette · `Mod+T` new tab · `Mod+A` select all.

Implementation: `Command` holds a list of `KeyBinding(mod, shift, alt, key)` instead of one `defaultKey`, so a command can have several bindings (F5 and `Mod+C`). The key bar shows the first binding.

**Function keys**

| Key | Plain | Shift | Alt |
|---|---|---|---|
| F1 | Help | | Left panel drive list |
| F2 | Rename | | Right panel drive list |
| F3 | View | | |
| F4 | Edit (external editor) | New file | |
| F5 | Copy | Copy within the same panel (with new name) | |
| F6 | Move | Rename | |
| F7 | Make folder | | Find |
| F8 | Delete (to trash) | Delete permanently | |
| F9 | Menu | | |
| F10 | Quit | | |

### 3.5 Behaviors
- **What an operation acts on:** the selection if there is one, otherwise the item under the cursor. The target is always the opposite panel's folder (editable in the confirmation dialog).
- **Delete:** F8 moves to the trash, Shift+F8 deletes permanently. Both ask for confirmation. If no trash is available the dialog says so and offers permanent delete.
- **Copy and move:** preserve timestamps, copy symlinks as links, never follow them silently. Errors (permission denied, file locked, name too long) offer retry, skip, skip all or abort. Move on the same volume is a rename; across volumes it is copy then delete.
- **F4 editor:** runs a user-configured external editor command (default: the OS associated editor). There is no built-in editor.
- **Command line:** runs in the active panel's folder through the OS shell. Output goes to an external terminal in v1; there is no embedded terminal.
- **Startup and shutdown:** restore both panels' locations, sort and columns, theme and window bounds. Settings and logs live in the OS config directory.
- **Language:** English only in v1. User-visible strings live in resource bundles so translation can be added later.
- **Mouse:** drag and drop between the panels (copy, Shift for move) and a context menu are supported, but secondary to the keyboard.
- **Not in v1:** a third-party plugin API. The NIO file-system and `Command` seams stay internal, so a plugin system can be added later without a rewrite.

## 4. Key decisions

| Decision | Choice | Why |
|---|---|---|
| Java | 25 LTS | Matches local JDK; virtual threads, records, sealed types, final FFM |
| UI | JavaFX 25 | Requested; CSS theming; good table control |
| Concurrency | Virtual threads for I/O; FX thread for UI only | Simple blocking code, scales |
| Core independence | No JavaFX or OS code in core | Testable on in-memory file systems |
| Persistence | JSON settings; no database in v1 | Human-editable; commander tools are configuration-heavy |
| Virtual file system | JDK NIO `FileSystem`/`Path`, no custom provider interface | The JDK already provides pluggable file systems (zip built in, `jimfs` for tests); avoids a duplicate abstraction |
| Core ↔ UI state | Core's own listener API; `ui` adapts to JavaFX properties | Core stays free of every JavaFX module and testable without a toolkit |
| Naming | `Command` = user action, `UndoStep` = reversible operation step | One word, one meaning |
| Abstraction rule | Create an interface only when two real implementations exist (e.g. per-OS platform services); otherwise a plain class | Keeps refactoring cheap; avoids speculative SPIs |
| Extensibility | NIO providers and the command registry, internal only | Archives/remote added without core changes; no third-party plugin API in v1 |
| Modules | JPMS `module-info` per module | Clean boundaries, enables jlink |
| Package | `com.devlambda.mandorla` (per module: `.core`, `.platform`, `.ui`, `.app`) | Decided |
| F4 editor | External | No built-in editor to build or maintain |
| Dark mode | JavaFX's OS color scheme preference, manual override in settings | No native Registry/NSAppearance code needed in the platform module |
| Build | Maven wrapper (`mvnw`) committed | Same Maven version for everyone and CI |

## 5. Maven

- Parent: `<release>25</release>`, dependency management for JavaFX (`javafx.version`), JUnit 5, TestFX, Jackson, commons-compress (archives); plugins: compiler, surefire, enforcer (JDK ≥ 25).
- **Checkstyle** (`checkstyle.xml` at the repo root, see `CLAUDE.md`): `maven-checkstyle-plugin` in the parent pom, bound to the `validate` phase, failing the build on any violation. Modules reference the shared file through `${maven.multiModuleProjectDirectory}`. Conventions: 3-space indentation, 120 columns, no block-bodied lambdas as direct call arguments.
- **Maven wrapper:** `mvnw`/`mvnw.cmd` and `.mvn/wrapper` are committed; the documented build command is `./mvnw verify`.
- `mandorla-app`: `javafx-maven-plugin` (`./mvnw javafx:run`), jlink, and `jpackage` profiles `-Pwin`, `-Pmac`, `-Plinux`.
- Base package `com.devlambda.mandorla`, with the module name as the last segment (`com.devlambda.mandorla.core` etc.). JPMS module names match the package names.
- Stylesheets live in `mandorla-ui/src/main/resources/com/devlambda/mandorla/ui/css/` as `base.css`, `light.css`, `dark.css` (see `UI-DESIGN.md`).
- The project is a git repository.

## 6. Testing
- core: unit tests on in-memory file systems (jimfs); operation engine tests for conflicts, cancel, partial failure, undo, cross-provider copy.
- ui: view-model/command tests without the toolkit; TestFX smoke tests (headless Monocle in CI) for panel switching and F5/F6/F8 flows.
- platform: per-OS contract tests in a CI matrix.
- Performance: list a 200k-entry directory; first paint under 200 ms, no FX-thread stalls.

## 7. Risks / open questions
- Native trash, icons and clipboard on three OSes is the largest effort → SPI with fallbacks from the start.
- JavaFX `TableView` performance with huge folders and icons → virtualization and an icon cache.
- Edge cases: long paths, symlinks/junctions, case sensitivity, permissions → an explicit `PathPolicy` in core.
- Theme CSS overrides Modena (JavaFX's default stylesheet) and has not been rendered yet; expect visual tuning during M1.
- Open: whether JavaFX honors a font-family fallback list or only the first family (currently set to Segoe UI / Consolas only, which is Windows-specific; per-OS fonts needed before the macOS and Linux builds).

Decided: package `com.devlambda.mandorla`, external F4 editor, no plugin API in v1, Maven wrapper included, git repo.

## 8. Status

**Done**
- Scaffold: git repo, Maven wrapper, parent pom, `core`, `ui`, `app`, Checkstyle enforced.
- **M1 Panels**, verified by 44 core tests and by driving the running app: two panels, active/inactive styling, details table (name, size, modified), sort by header click, natural name order with folders first, Tab/Shift+Tab to switch, Enter to open (folders navigate, files go to the OS default application), Backspace to go up (cursor returns to the folder just left), back/forward (Alt+Left/Right), refresh (`Mod+R`), hidden-file toggle (`Mod+Period`), path bar (`Mod+L`, Enter to go, Esc to cancel), drive menu (Alt+F1 left, Alt+F2 right), double-click to open, load progress and errors in the panel footer, light/dark theme following the OS (`Platform.getPreferences()` confirmed to exist in JavaFX 25).

**M1 deviations from this document**
- `PathPolicy` is not written yet; nothing in M1 needed it. It arrives with the first feature that does (case-insensitive name collisions in M2).
- No file-system watcher yet; panels refresh on demand. Watching comes with M2's operations, which change directories.
- Only the first batch (500 entries) of a directory is published while it loads; the complete sorted listing replaces it when the load finishes.
- The selection (Ins/Space marks) is M2; M1 has only the cursor.

**Known issues / to check**
- Probing drive letters (`Roots.of`) runs on the UI thread when the drive menu opens; a disconnected network drive could stall it (A:\ and B:\ show up on the development machine).
- Hidden files follow the OS definition: on Windows only entries with the hidden attribute, so dot-folders are visible.
- Key dispatch uses a scene-level filter and a text-field guard (only F-keys dispatch while typing); `Mod+C/V/X` aliases arrive with M2.
- The window title bar stays light under the dark theme (it belongs to the OS).
- jlink with JPMS works (`./mvnw -pl mandorla-app javafx:jlink` produces a 90 MB runtime image, 29 MB zip, that starts and shows the panels; only `core`, `ui`, `app` and the JavaFX modules are in it). Still open: dependencies without a module descriptor (e.g. commons-compress for archives in M5) and `jpackage` installers (M6). The image start-up prints a JavaFX native-access warning; add `--enable-native-access=javafx.graphics` to the launcher options.

**M2 Operations: done so far** (verified by 118 core tests and by driving the running app against a scratch folder)
- **Marking:** Ins/Space mark and move down, `Mod+A` all, `Mod+Shift+A` none, `+`/`-` (numpad or main keyboard) mark/unmark by wildcard pattern (`*.txt;*.md`), `*` invert files. Marks are cleared on navigation and after an operation, survive a refresh, and are dropped for entries that disappear or are hidden. The footer shows "N marked (size) of M".
- **Operation engine** (`core.operation`): an `Operation` (copy, move, delete, make folder, rename) is planned into steps with known totals, then run by an `OperationRunner`; jobs queue and run one at a time. Contents are written to a `.mandorla-part` file and moved into place, so a failed or cancelled copy leaves no partial target. Move is a rename within one volume and copy-then-delete across volumes or when merging into an existing folder (entries that were skipped stay in the source). Links are copied as links and never followed on delete. Conflicts offer overwrite, skip, keep both (`name (2).ext`), overwrite if newer, abort, each with "apply to all"; errors offer retry, skip, skip all, abort.
- **Commands:** F5 or `Mod+C`/`Mod+V` copy, F6 or `Mod+X` move (both to the other panel's folder, editable in a dialog), F2 or Shift+F6 rename (the entry under the cursor), F7 new folder, F8 or Shift+F8 delete with confirmation. Delete is **permanent** until trash support exists (the confirmation says so).
- **UI:** the F-key bar (clickable), a dock above it listing running operations with progress and Cancel, dialogs for target, name, delete, conflict and error. A worker thread that needs an answer blocks until the dialog is answered.

**M2 still to do**
- **Trash:** F8 should move to the Recycle Bin/Trash and Shift+F8 delete permanently; needs a platform service (FFM on Windows).
- **Undo** for move, rename, new folder and trash, with an `UndoStep` journal.
- **Directory watcher** so panels update by themselves when operations (or other programs) change a folder; today the panels reload after an operation.
- Copy to a different file name, and a pause button.
- Known rough edge: a copy or move of many small files reports progress per step, so the byte bar can sit at zero for folders of empty files.

**Next:** trash, then undo and the watcher, then M3 (viewer, bookmarks, quick filter, command line).
