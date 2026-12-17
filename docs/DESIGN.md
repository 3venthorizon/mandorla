# Mandorla: what it does

A dual-panel file manager driven by the keyboard, in the tradition of Norton Commander, that asks for as little reading as possible. A mandorla is the overlap of two circles: two panels, source and target, are the heart of the app.

How it looks is in `UI-DESIGN.md`, how it is built in `ARCHITECTURE.md`. Update this file when a feature is added or changed.

Mandorla is released under the MIT License, see `LICENSE`.

## Principles

1. **Two panels, always.** One is active; the other is the target. Nobody is asked where to copy to.
2. **Recognize, don't read.** Icons, colour and position carry the meaning. Text is for names, sizes and questions.
3. **Nothing is lost by accident.** Nothing is overwritten without an answer, deleting goes to the Recycle Bin (on Linux, the trash), and where it cannot, that is a separate question with its own key.
4. **Never block the window.** Files are listed, copied and opened in the background.
5. **Everything is a command.** Keys, toolbar and palette all come from one registry.

## Features

### Finding your way
- Where files have a Unix mode, owner and group, a panel shows them in two more columns. With too little room for both, the owner of the file at the cursor is in the footer instead.
- Each panel has a breadcrumb path, sorting by any column, and a history (back and forward). Folders come first.
- A folder tree stands on each outer side and follows its panel. Both trees read from left to right.
- Favourite folders get a star. Recent folders are remembered.
- The **command palette** searches favourites, commands (recently used first), recent folders and the files of the active panel.

### Working with files
- What a command acts on: the marked entries, or else the one at the cursor.
- **Copy and move** go to the other panel and queue up, with progress and a stop button. A copy that is stopped leaves no partial file.
- When a name is taken: keep both, replace, skip or stop, if wanted for all. Two folders of the same name are merged.
- Links are copied as links and never followed.
- **Delete** goes to the Recycle Bin. What the bin cannot take is offered as permanent deletion.
- **Undo** takes back the latest copy, move, rename, new folder or change of permissions, then the one before it, for the last 50 until the app closes.
  - It overwrites nothing. A copy is removed only if it is unchanged and its original still exists.
  - A file that was replaced cannot be brought back, and neither can a deletion.
- **Permissions** changes who may read, write and run, by button or by number (`750`), and the owner and group. Only on file systems that have these, so not on Windows drives.
  - Where the marked files differ, the card says so, and they keep what they have unless it is changed. Special bits (setuid, setgid, sticky) are kept unless a fourth digit is typed. Links are passed over.
  - It does not look into folders. Changing the owner normally needs an administrator.
- **Compare** marks in both panels what is missing or older on the other side. It does not look into folders.

### Looking and opening
- **Open** does what the operating system does by default: it runs a program or script, in its own folder, and opens anything else in the app for its type.
- **View** shows text, pictures and how many items a folder holds in the opposite panel, and follows the cursor. Its button stays selected while it is open.
- **Edit** uses the editor chosen in the settings, or else VS Code, or else Notepad (on Linux, the text editor of the desktop). It never runs a file.
- **Terminal** opens in the active folder.

### Settings
A card below the button at the top right. Every choice takes effect at once:
- **Theme:** the same as the operating system (the default), light or dark.
- **Editor:** a program of the user's choice, or the one Mandorla finds.
- **Hidden files:** shown or not, in both panels.

### Remembered between runs
Both folders, sorting, hidden files, tree widths, the window, favourites, recent folders and commands, and the settings. These are in `%APPDATA%\Mandorla\settings.properties` on Windows and in `~/.config/mandorla/settings.properties` on Linux.

## Keys

`Mod` is Ctrl, or Cmd on a Mac. While typing in a field, only the function keys run commands.

| Keys | Command |
|---|---|
| Tab | Switch panel |
| Enter | Open |
| Backspace, Alt+←, Alt+→ | Up, back, forward |
| Back and forward buttons of the mouse | Back, forward, in the panel under the pointer |
| F2, Shift+F6 | Rename |
| F3 | View |
| F4 | Edit |
| F5, Mod+C, Mod+V | Copy to the other panel |
| F6, Mod+X | Move to the other panel |
| F7 | New folder |
| F8, Delete | Delete |
| Alt+Enter | Permissions |
| Mod+Z | Undo |
| Space, Insert | Mark |
| Shift+↑ ↓ Home End | Mark a range |
| Mod+A, Mod+Shift+A, Esc | Mark all, unmark all |
| Mod+D | Add or remove favourite |
| Mod+. | Show hidden files |
| Mod+R | Refresh |
| Mod+U, Alt+O | Swap panels, same folder in both |
| Mod+Shift+P | Command palette |
| Mod+, | Settings |

Compare and Terminal have no key; they are in the toolbar and the palette.

## Next

Ideas, not decided: tabs, changing keys, arranging favourites, more kinds of preview, a filter while typing, dragging files, synchronizing folders, searching below a folder, looking into archives.

## Known limits

- Panels refresh after Mandorla's own work. Changes made by other programs show after a refresh (Mod+R).
- Upgrading or uninstalling clears the whole installation folder, so it must not hold anything else.
- On Linux it was tried on Ubuntu, Debian and Fedora without a desktop, so its window frame there is unchecked. The `.tar.gz` needs GTK 3 to be installed; the packages bring it in.
- On a Mac it is untested, and there is no installer.
