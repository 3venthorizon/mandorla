# Mandorla: reset and design-first restart

> **Carried out on 14 and 15 December 2026, kept as a record.** What holds now is in `../DESIGN.md`, `../UI-DESIGN.md` and `../ARCHITECTURE.md`. Of the three visual directions, A was chosen. Tabs and a key overlay were drawn up here but not built.

## Context
The first attempt at mandorla (8 commits, M1 panels and most of M2 operations, JavaFX) looks dated, and its buttons force the user to read: text labels, an F1–F10 key bar and text-heavy dialogs. The user also dislikes the code and architecture. They want the code gone and the design settled before any code is written again.

Their decisions:
- Delete the code; keep `DESIGN.md` and `UI-DESIGN.md` only as **input**, not as the spec.
- Visual mockups come first, then the design docs, then code.
- In v0, activating a side shrank the inactive panel's contents, and the active frame was too weak to notice. Both must be fixed by design.
- New concept to try: the main toolbar becomes a **vertical divider in the center** between the left and right panels.
- **Folder trees on both outer sides** are a requirement: `left tree | left panel | right panel | right tree`. The previous model mentioned this only in an uncommitted edit to `DESIGN.md`, which points to a section 3.6 that was never written. So it is not designed at all yet.
- The stack stays JavaFX (the user did not call it the problem).

## Step 1: Wipe the code (one commit on master)
- Delete `mandorla-core/`, `mandorla-ui/`, `mandorla-app/`, `target/`, `pom.xml`, `mvnw`, `mvnw.cmd` and `.mvn/`. The build scaffold is cheap to recreate once the architecture is redone.
- Move `DESIGN.md` → `docs/input/DESIGN-v0.md` and `UI-DESIGN.md` → `docs/input/UI-DESIGN-v0.md`, with the uncommitted tree edit included. This makes clear they are raw material.
- Keep `CLAUDE.md`, `checkstyle.xml`, `.gitignore` and `.gitattributes` (the user's own conventions).
- The old code stays in git history (no rewrite), so it can be recovered but stays out of sight.
- Commit: "Scrap first attempt; keep design docs as input".

## Step 2a: Set up FigCraft (the ArtCraft standalone app)
The user chose FigCraft, a standalone, open-source Figma-like editor written in Rust, which can be controlled through its MCP server. I found it in only one directory listing, so it is unverified until installed.
- The user installs FigCraft and registers its MCP server with Claude Code (`claude mcp add ...` as its README says). I can give the exact command once the user points me to the repository or README.
- In a new session, confirm that the FigCraft MCP tools show up. Then run a smoke test: create a file and a frame with a rectangle, an icon and text, read it back, and change it.
- Check what it can do for: components and variants (active and inactive panel states), shared styles or tokens (colors, type, spacing), prototype links between frames, and export (PNG or SVG for review, and tokens for JavaFX CSS).
- **Fallback:** if the MCP server can't create or edit designs reliably, use clickable HTML mockups (private artifacts; call the artifacts `guide` with intent `design` first). If FigCraft can't prototype the focus switch, a single small HTML prototype tests only that interaction.

## Step 2b: Visual mockups (in FigCraft)
All design work lives in one FigCraft file, `mandorla.fig*`, saved under `docs/design/` in the repo so it is versioned.

**Design goals the mockups must meet** (they become the new principles):
1. **Recognize, don't read.** Actions are icons with tooltips and visual cues, not text buttons. Text appears only where it carries information (file names, paths, sizes).
2. **Show the direction.** Copy and move are visibly source → target, for example an arrow or glow toward the inactive panel when an operation is pending or running.
3. **Keys on demand.** No permanent F-key bar. Holding a modifier (or pressing `?`) overlays the bindings. There is a command palette (`Mod+Shift+P`). The keyboard stays first-class but invisible until wanted.
4. **Quiet chrome, strong focus.** The active panel is obvious at a glance; everything else recedes.
5. **Inline over modal.** Progress, conflicts and confirmations appear in place (a toast, an inline bar or a popover) instead of a dialog where possible.
6. **Activation never changes layout.** Making a panel or tree active must not resize, shrink or shift anything. In v0, activating a side shrank the inactive panel's contents, probably because the border went from 1px to 2px or the SplitPane recomputed. The fix: every panel always reserves the same frame width, and the active state only changes color and weight (or uses an overlay that takes no layout space). Divider positions are fixed by the user, never by focus.
7. **Unmistakable active frame.** The active panel is visible from across the room: a thick accent frame (for example 3px, always reserved), an accent-tinted header or path bar, and a dimmed inactive side (muted text, no cursor row). This must be noticeable without reading anything.
8. **Central toolbar as the mandorla's divider.** The main toolbar becomes a slim **vertical** bar in the middle, between the left and right panels, splitting the two hemispheres. Its icons are directional: copy and move arrows point from the active panel to the inactive one and flip when focus moves. Other actions (new folder, delete, swap panels, mirror, compare) sit there as icons with tooltips. This replaces the F-key bar and the top toolbar, and it carries goal 2 (show the direction).
9. **Implementable in JavaFX.** Only what JavaFX CSS and nodes can do: rounded corners, drop shadows, SVG icons (Ikonli + an open icon set such as Lucide or Material Symbols), no backdrop blur and no web-only effects.

**What gets mocked**, in 3 distinct visual directions (for example *Fluent/Windows 11-like*, *editor-like à la Zed/VS Code*, *calm Finder/Marta-like*):
- The main window: `left tree | left panel | center toolbar | right panel | right tree`, path as breadcrumbs, tabs, a footer with marked count and free space, light and dark.
- Switching focus left ↔ right (and tree ↔ panel): the frame is clearly visible, **no pixel of layout moves**, and the center toolbar's arrows flip direction.
- Marking several files and a copy in progress (the direction cue, inline progress).
- A conflict while copying (inline resolution).
- The key overlay while a modifier is held, and the command palette.

Each direction is a page of frames built from shared components (panel with active and inactive variants, tree, center toolbar, breadcrumb, row states) and shared color, type and spacing styles for light and dark. Prototype links connect the frames for the focus switch, the key overlay and the palette. The user reviews the directions in FigCraft and picks or combines one, and we iterate until it is approved.

## Step 3: New design docs from the approved mockup
- `docs/UI-DESIGN.md`: tokens (colors, type, spacing, radii, icon set) exported or read from the FigCraft styles, so the file and the docs cannot drift; components; the tree-panel layout and behavior (does the tree follow the panel, can it be collapsed, how focus moves tree ↔ panel).
- `docs/DESIGN.md`: features and milestones reworked from `docs/input/DESIGN-v0.md`. Architecture is redone with the user, aiming smaller than v0, for example starting with `core` + `app` and adding modules (platform, archives) only when a feature needs them. Before writing it, ask what specifically felt wrong in the old architecture.
- Mockups stay linked from the docs as the visual reference.

## Step 4 (later, separate approval): code
Rebuild the scaffold and implement M1 against the approved mockup. Out of scope for this plan.

## Verification
- Step 1: `git status` is clean after the commit, only the kept files and `docs/input/` remain, and `git log` still shows the old commits.
- Step 2a: the FigCraft MCP tools are listed, and the smoke-test frame can be created, read back and edited.
- Step 2b: each direction exists in light and dark, and nothing in it is impossible in JavaFX (checked against goal 9). For layout stability, read back the bounds of every panel, tree and toolbar node in the active-left and active-right frames through the MCP server: they must be identical. (If the HTML fallback is used, compare `getBoundingClientRect()` before and after the switch instead.)
- Step 3: the user approves the mockup and the docs before any code.
