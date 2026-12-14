# Mandorla – UI Design System

A modern, keyboard-first design system for the dual-panel file manager. Emphasizes clarity, efficiency, and accessibility while maintaining a contemporary aesthetic.

## 1. Design Philosophy

1. **Information hierarchy** – Most important content is always visible; secondary info doesn't clutter the layout
2. **Keyboard-first visuals** – Key bindings are always visible (key bar), focus states are clear and distinct
3. **Scannable** – High contrast between active/inactive; structured table layout for quick visual parsing
4. **Minimal chrome** – No unnecessary decorations; every pixel serves a purpose
5. **Consistent spacing** – Predictable rhythm makes the interface feel intentional
6. **Accessibility first** – WCAG AA compliance; sufficient color contrast, clear focus indicators

## 2. Color System

### 2.1 Light Theme

**Base Palette:**
- **Background**: `#FFFFFF` (white)
- **Surface**: `#F5F5F5` (light gray, for secondary surfaces)
- **Border**: `#E0E0E0` (light border)
- **Text Primary**: `#1A1A1A` (near-black)
- **Text Secondary**: `#5A5A5A` (medium gray)
- **Text Tertiary**: `#A0A0A0` (light gray)
- **Divider**: `#EBEBEB` (subtle divider)

**Semantic Colors:**
- **Focus/Active**: `#0078D4` (blue - accent)
- **Selection Background**: `#E3F2FD` (light blue)
- **Selection Text**: `#0078D4` (blue)
- **Hover Background**: `#F0F0F0` (light gray)
- **Disabled**: `#BDBDBD` (gray)
- **Error**: `#D32F2F` (red)
- **Warning**: `#F57C00` (orange)
- **Success**: `#388E3C` (green)
- **Info**: `#1976D2` (blue)

**Panel-Specific:**
- **Active Panel Border**: `#0078D4` (blue - 2px)
- **Inactive Panel Border**: `#E0E0E0` (gray - 1px)
- **Active Panel Header Background**: `#F5F5F5`
- **Inactive Panel Header Background**: `#FAFAFA`

### 2.2 Dark Theme

**Base Palette:**
- **Background**: `#1E1E1E` (dark gray)
- **Surface**: `#2D2D2D` (medium dark gray, for secondary surfaces)
- **Border**: `#3A3A3A` (dark border)
- **Text Primary**: `#E0E0E0` (light gray)
- **Text Secondary**: `#B0B0B0` (medium gray)
- **Text Tertiary**: `#707070` (dark gray)
- **Divider**: `#363636` (subtle divider)

**Semantic Colors:**
- **Focus/Active**: `#58A6FF` (bright blue - accent)
- **Selection Background**: `#1A3A52` (dark blue)
- **Selection Text**: `#58A6FF` (bright blue)
- **Hover Background**: `#333333` (medium gray)
- **Disabled**: `#505050` (gray)
- **Error**: `#F85149` (bright red)
- **Warning**: `#FFA657` (bright orange)
- **Success**: `#3FB950` (bright green)
- **Info**: `#79C0FF` (bright blue)

**Panel-Specific:**
- **Active Panel Border**: `#58A6FF` (bright blue - 2px)
- **Inactive Panel Border**: `#3A3A3A` (gray - 1px)
- **Active Panel Header Background**: `#2D2D2D`
- **Inactive Panel Header Background**: `#272727`

## 3. Typography

### 3.1 Font Family
- **Primary**: "Segoe UI" on Windows; "-apple-system"/"Helvetica Neue" on macOS; system sans-serif on Linux (see 8.2)
  - Clean, modern system fonts for consistency across platforms
- **Monospace**: "Consolas" on Windows; "Menlo"/"Monaco" on macOS; system monospace on Linux
  - For file paths, file names (optional), and viewer content

### 3.2 Font Sizes & Weights

| Element | Size | Weight | Line Height |
|---------|------|--------|-------------|
| Window Title | 13pt | 600 | 1.2 |
| Panel Header (path) | 12pt | 500 | 1.4 |
| Table Header | 11pt | 600 | 1.4 |
| Table Body | 11pt | 400 | 1.5 |
| Status Bar | 10pt | 400 | 1.4 |
| Dialog Title | 13pt | 600 | 1.2 |
| Button Label | 11pt | 500 | 1.4 |
| Key Bar (F1–F10) | 10pt | 500 | 1.2 |
| Menu Item | 11pt | 400 | 1.4 |

## 4. Spacing & Layout Grid

**Base Unit**: 4px

| Scale | Value | Usage |
|-------|-------|-------|
| xs | 4px | Tight spacing, icon gaps |
| sm | 8px | Compact spacing, button padding |
| md | 12px | Standard spacing, cell padding |
| lg | 16px | Panel margins, section spacing |
| xl | 24px | Dialog padding, major sections |
| xxl | 32px | Window padding |

### 4.1 Common Measurements

- **Button Height**: 32px (padding 6px vertical, 12px horizontal)
- **Table Row Height**: 24px (padding 2px vertical, 4px horizontal)
- **Panel Border Width**: 1px (inactive) / 2px (active)
- **Toolbar Height**: 32px (key bar)
- **Status Bar Height**: 24px
- **Path Bar Height**: 28px
- **Dialog Minimum Width**: 400px
- **Dialog Maximum Width**: 600px

## 5. Component Library

### 5.1 Buttons

**Primary Button** (default action)
- Background: Focus color (`#0078D4` / `#58A6FF`)
- Text: White / Light text
- Padding: 6px vertical, 12px horizontal
- Border Radius: 2px
- Hover: Darken by 10%
- Focus: 2px focus ring, offset 2px

**Secondary Button** (alternative action)
- Background: Surface color
- Text: Text Primary
- Border: 1px, Border color
- Padding: 6px vertical, 12px horizontal
- Border Radius: 2px
- Hover: Background → Hover Background
- Focus: 2px focus ring

**Ghost Button** (minimal action)
- Background: Transparent
- Text: Text Primary
- Border: None
- Padding: 6px vertical, 12px horizontal
- Hover: Background → Surface
- Focus: 2px focus ring

### 5.2 Tables (FileTableView)

- **Header**: Text Secondary, background Surface (light) / Medium dark gray (dark)
- **Row Height**: 24px
- **Column Padding**: 4px horizontal
- **Alternating Rows**: None (keep consistent for clarity)
- **Selected Row**: Selection Background with Selection Text color
- **Hover Row**: Hover Background
- **Focus Indicator**: 2px border on table cell, Focus color
- **Sort Indicator**: ▲/▼ in header, Focus color

### 5.3 Input Fields

- **Height**: 28px
- **Padding**: 4px vertical, 8px horizontal
- **Border**: 1px, Border color
- **Border Radius**: 2px
- **Background**: Background
- **Focus**: 2px focus ring, Focus color
- **Placeholder Text**: Text Tertiary
- **Disabled**: Disabled color background, Text Tertiary text

### 5.4 Panels (PanelView)

- **Border**: 1px or 2px depending on active/inactive state
- **Background**: Background
- **Active Panel Border Color**: Focus color
- **Inactive Panel Border Color**: Border color
- **Path Bar**: Surface background, Text Primary text
- **Selection Info**: Text Secondary, 10pt font

### 5.5 Dialogs

- **Background**: Background (matches main window)
- **Border**: 1px, Border color
- **Title**: 13pt, 600 weight, Text Primary
- **Content Padding**: 16px
- **Button Group Padding**: 12px top (border divider above)
- **Shadow**: Elevation 8 (20% opacity, 8px blur)

### 5.6 Key Bar (F1–F10)

- **Background**: Surface
- **Border Top**: 1px, Border color
- **Height**: 32px
- **Button Width**: Equal, divided across window width
- **Button Label**: Text Primary, 10pt
- **Active Modifier (Shift/Mod/Alt)**: Text Secondary (lighter shade); while a modifier is held the key bar relabels to the bindings for that modifier (see the function-key table in `DESIGN.md`)
- **Focus**: Background → Hover Background
- **Text Align**: Center

### 5.7 Status Bar

- **Background**: Surface
- **Border Top**: 1px, Border color
- **Height**: 24px
- **Text**: Text Secondary, 10pt
- **Padding**: 4px horizontal
- **Alignment**: Left-aligned content, right-aligned info (free space)

## 6. Interaction Patterns

### 6.1 Focus Management

- **Visible Focus Indicator**: 2px solid outline, Focus color, offset 1–2px outside element
- **Tab Order**: Left panel → Right panel → Command line → Key bar buttons (top to bottom, left to right)
- **Focus Ring**: Only visible when keyboard navigation is active (not on mouse click)

### 6.2 Active / Inactive States

- **Active Panel**: 
  - Border: 2px, Focus color
  - Selection: Selection Background + Selection Text color
  - Cursor visibility: Blinking text cursor (if editing) or highlight on row
- **Inactive Panel**: 
  - Border: 1px, Border color
  - Selection: Muted, faded Selection color (lighter opacity)
  - No cursor, no row highlight

### 6.3 Hover States

- **Tables**: Row background → Hover Background
- **Buttons**: Background darkens by 10%, text remains
- **Menu Items**: Background → Hover Background
- **Disabled**: No hover state

### 6.4 Disabled State

- **Text**: Disabled color
- **Background**: Lighter (light theme) / darker (dark theme) than normal
- **Cursor**: Not-allowed or default
- **No interactions**: No focus ring, no hover

## 7. Accessibility

- **Color Contrast**: All text meets WCAG AA (4.5:1 for body text, 3:1 for large text)
- **Focus Indicators**: Always visible, minimum 2px, minimum 3:1 contrast
- **Keyboard Navigation**: All interactive elements reachable via Tab/Shift+Tab
- **Screen Reader**: JavaFX accessibility properties (`accessibleRole`, `accessibleText`, `accessibleHelp`) set on custom controls (panels, key bar buttons, dialogs); no ARIA markup (JavaFX has none)
- **Motion**: No auto-animations; prefer short transitions (< 300ms) for smooth feedback
- **Text Sizing**: Supports OS display scaling up to 200% without loss of functionality; sizes in the stylesheet mix `pt` (text) and `px` (layout), so scaling is verified by testing, not assumed

## 8. Implementation Notes

### 8.1 CSS Architecture

- `base.css`: all component rules; contains no colors, only references to variables
- `light.css` and `dark.css`: only the `.root` variable definitions (colors, fonts, sizes); one of them is loaded after `base.css`, so switching themes means swapping that one stylesheet
- All custom variables use the `-mnd-` prefix (for example `-mnd-bg`, `-mnd-focus`). Never name a variable `-fx-*`: those are real JavaFX properties, and a name such as `-fx-border-color` collides with the actual property
- Panels are inactive by default; `PanelView` adds the `active` style class to the active one
- Component style classes: `.panel-view`, `.panel-header`, `.panel-footer`, `.key-bar`, `.status-bar`, `.primary`, `.secondary`/`.tertiary` (labels), `.mono`, `.row-only-here`/`.row-newer`/`.row-different` (compare highlighting), `.text-*`, `.bg-*`
- Avoid hardcoded colors; always use variables
- Only colors, fonts and other theme-dependent values are variables. Lengths (heights, border widths) are written literally in `base.css`: JavaFX fails to resolve a variable used as a length (`ClassCastException ... cannot be cast to Size` when it is looked up for `-fx-border-width`)
- Layout concerns CSS cannot express (equal-width key bar buttons) are handled in code with HBox/GridPane constraints

### 8.2 Platform-Specific Tweaks

- **Windows**: Segoe UI and Consolas (current defaults); consider Windows 11 Fluent Design cues (subtle shadows)
- **macOS**: system font (SF) and Menlo/Monaco; may adjust spacing for Retina displays
- **Linux**: system font stack, test on common DMs (GNOME, KDE)
- Per-OS font variables are set by loading a small OS-specific overlay or by overriding `-mnd-font-family`/`-mnd-font-mono` at startup; to be done before the first non-Windows build

### 8.3 Dark Mode Detection

- Follow the OS setting through JavaFX's platform preferences (color scheme and its change notifications) and switch between `light.css` and `dark.css` at runtime
- User preference in settings.json (system / light / dark) overrides detection
- Exact API to be confirmed against the JavaFX 25 documentation when implemented; no native code in the platform module is expected for this

## 9. Mockup & Reference

See `mandorla-ui/src/main/resources/com/devlambda/mandorla/ui/css/` (`base.css`, `light.css`, `dark.css`) for implementation. Only the empty window shell has been rendered so far, with no CSS parse errors; the component rules are untested against real controls.
Mockups of key screens are planned for review before development begins.
