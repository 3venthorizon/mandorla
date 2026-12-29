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
- Each file has the icon of its kind: picture, video, music, archive, document, spreadsheet, presentation, PDF, code, text or program, told by its extension.
- **Groups** put headers in a panel, as Explorer does: by type (the kinds above), by size (empty, tiny under 16 KB, small to 1 MB, medium to 128 MB, large to 1 GB, huge to 4 GB, gigantic), or by modified date (today, yesterday, earlier this week, last week, earlier this month, last month, earlier this year, then each year). Mod+G goes from one to the next and back to none. The button with the groups icon above the icons, a right-click on a column title, and the palette offer each; a right-click on a column title also sorts by it. The groups keep their order whatever the sort, which orders the files within each group. The cursor and marks pass over the headers.
- A folder tree stands on each outer side and follows its panel. Both trees read from left to right.
- Favourite folders get a star. Recent folders are remembered.
- The **command palette** searches favourites, commands (recently used first), recent folders and the files of the active panel.

### Working with files
- What a command acts on: the marked entries, or else the one at the cursor.
- **Copy and move** go to the other panel and queue up, with progress and a stop button. A copy that is stopped leaves no partial file.
- When a name is taken: keep both, replace, skip or stop, if wanted for all. Two folders of the same name are merged.
- Links are copied as links and never followed.
- **Delete** goes to the Recycle Bin. What the bin cannot take is offered as permanent deletion.
- **Dragging** with the mouse: drag a row to the other panel with the left button to copy, with the right button to move. While dragging, a red strip at the bottom of the panel deletes what is dropped on it, after the usual question. A drag from a marked row takes all marked entries; from any other row, only that one, and the marks stay. A drop goes to the folder the other panel shows, as F5 and F6 do. Esc stops a drag. Dragging to and from other programs is not possible.
- **Invert marks** marks what was not marked and unmarks the rest; with nothing marked, it marks everything.
- **Undo** takes back the latest copy, move, rename, new folder, change of permissions or of properties, then the one before it, for the last 50 until the app closes.
  - It overwrites nothing. A copy is removed only if it is unchanged and its original still exists.
  - A file that was replaced cannot be brought back, and neither can a deletion.
- **Permissions** changes who may read, write and run, by button or by number (`750`), and the owner and group. Only on file systems that have these, so not on Windows drives.
  - Where the marked files differ, the card says so, and they keep what they have unless it is changed. Special bits (setuid, setgid, sticky) are kept unless a fourth digit is typed. Links are passed over.
  - It does not look into folders. Changing the owner normally needs an administrator.
- **Properties** (F9) shows, over the other panel like the preview and in its place, what the system knows of the entry at the cursor, or a summary of the marked ones. It follows the cursor and the marks.
  - General: folder, link target, size in bytes, type; for folders the files, folders and bytes they hold, counted in the background and stopped when the cursor moves. Times: created, modified, accessed, and on Linux changed. Access: owner, group, permissions, and on Windows the attributes Read-only, Hidden, System and Archive. Details: inode, device and hard links on Linux, extended attributes, and on Windows the alternate data streams. What a drive or server does not tell is left out.
  - Changed in place: an attribute with a click (where the marked files differ it is tinted, and a click sets it on all). The modified time in a card. Permissions and the name open their own cards. Each change can be undone, and the marks stay.
- **Compare** marks in both panels what is missing or older on the other side. It does not look into folders.

### Servers
Linux and Unix machines open in a panel over SFTP, the file service of SSH, and other servers over FTP. They then work like a drive: list, copy and move both ways and between two servers, view, rename, delete, undo, compare, and permissions.
- **Connect to server** asks for `user@host`, or `user@host:port`, and remembers it. For FTP it is `ftp://user@host`, `ftps://user@host` where the server is encrypted from the start (port 990), or `ftp://host` to sign in as everybody. Tab goes to the key file and then through the servers used before. Servers are also in the command palette. The connected ones stand below the drives in the trees. The panel opens the user's own folder there.
- **The first time**, a server shows its fingerprint and has to be accepted. This is remembered in `~/.ssh/known_hosts`, which `ssh` uses too. A server that later shows another key is refused.
- **Signing in** uses the key file chosen for the server, then the usual ones in `~/.ssh`, then a password. The key file is chosen in the card of **Connect to server**, by its path or with the button beside it, and may have a passphrase, which is asked for at each connect. It is remembered for the server once the connection is made without a password; to change it, type the server again with another one. After a password, Mandorla offers to set up a key file of its own, `id_ed25519_mandorla`, so that the password is not needed again. It may be protected with a passphrase.
- Passwords and passphrases are kept in memory until the app closes. Only the password of an FTP server can be saved, if the user says so, and only where the system keeps passwords: the Credential Manager of Windows, or the keyring of a Linux desktop. Forgetting the server removes it.
- **FTP is encrypted** with TLS wherever the server offers it. Where it does not, Mandorla asks before it sends the password, once in each run of the app; a server that offered it before is refused. A certificate that is not publicly trusted, or is for another name, has to be accepted by its fingerprint. This is remembered in `known_certificates` beside the settings, and another such certificate later is refused.
- **FTP can do less:** it tells no free space and no time of access, makes no links, and cannot change the owner or group. Permissions and the modified time can be changed if the server allows it.
- **Disconnect** returns the panels that show the server to this computer. A connection that was lost is made again at the next action or refresh.
- Deleting on a server is always permanent, as there is no trash. Open, Edit, Terminal and favourites are for this computer only.
- Changing the owner or group over SFTP runs `chown` or `chgrp` on the server. The rest needs SFTP only.

### Archives
Zip (and jar), 7z, tar, tar.gz, tar.bz2 and tar.xz open like folders: Enter goes in, Backspace at the top comes back out with the cursor on the archive. The path runs through the archive, `C:\Downloads\photos.zip\2024`, and can be copied and typed back. An archive in an archive opens too.
- **Read only:** what is inside can be viewed, copied out (also by dragging, where the right button then copies too), opened, counted in the statistics and shown in the properties. Nothing in an archive can be moved, renamed, deleted or changed, and nothing can be put in one. The footer says "Read-only archive" in place of the free space.
- **Open** on a file inside takes out only that file, to a temporary folder, and opens it in its program. The temporary folder is deleted when the app closes.
- Edit, Terminal and favourites are for the folders of this computer, not for what is inside an archive.
- **Look inside as an archive** (Mod+Page Down) opens any file that is a zip, 7z or tar underneath, such as a .docx or .epub. **Open with its program** (Shift+Enter) opens an archive in its program in place of going in.
- An archive changed by another program is read again at the next look. Archives on servers are copied to this computer first.

### Looking and opening
- **Open** does what the operating system does by default: it runs a program or script, in its own folder, and opens anything else in the app for its type.
- **View** shows text, pictures and how many items a folder holds in the opposite panel, and follows the cursor. Its button stays selected while it is open.
- **Edit** uses the editor chosen in the settings, or else VS Code, or else Notepad (on Linux, the text editor of the desktop). It never runs a file.
- **Terminal** opens in the active folder.

### Statistics (F12)
The mockups are on the States page of `design/mandorla.figcraft`.

The active panel's folder in charts that are also its filter. It is shown over the other panel, in the place of the preview and the properties, and follows the active side.
- **Header:** the folder, how many items and bytes, a **Subfolders** switch (off at first; **Stop** appears beside it while counting) and Close. Below it a **Name** box (contains, any case, `*` and `?` allowed) and an **Extensions** box (`jpg png`). F12 puts the cursor in Name; Enter or ↓ returns to the list; Esc empties the box first, then returns.
- **One histogram per dimension,** from top to bottom: Size (0 B to 16 GB, logarithmic), Type (folders, the 8 most common extensions, the rest), Modified, Created and Accessed (by age: now, a day, a week, a month, a year, 5 years), and with subfolders Depth (0 to 5 and more). Folders on Size, and times a drive does not tell (created, on servers), have a place of their own at the start of the axis. With subfolders, a folder is as large as all the files below it: it lies on the Size axis, the panel shows that size, and sorting by size ranks the folders.
- **Filtering:** drag along an axis to choose a range; drag it to move it and its ends to resize it; a click beside it clears it, Shift+drag adds another range. On Type and Depth a click picks a column, and a drag, its handles and Shift work as on the other axes. Dimensions combine with AND, ranges on one dimension with OR, and the boxes count too. The title of an axis shows what is chosen, with × to clear it. The ⋮⋮ before a title moves the axis up or down; the order is remembered.
- **Every chart counts again.** Each counts what the others and the boxes let through, scaled to its own largest column, so a few files still fill it. A chart where something is chosen ignores its own choice: its columns outside the range are grey, to show what widening it would add. Each title says how many it counts. The entry at the panel's cursor is a dot on every axis.
- **The panel while filtered** shows only what matches, with a bar below the column titles: "23 of 4,120 · "lisbon" · .jpg .png · modified 2 days – 3 weeks ago", and × to clear everything (also Mod+Shift+F12). With subfolders, it lists what matches at every level, each row with its folder, dimmed, before the name.
- **The tree becomes an icicle** while Subfolders is on: the folders of the panel's folder as blocks, by size or by number of items, largest first; the folder itself on top, two levels below; a folder's own files are one outlined block. It is sized by what the charts keep, leaving out folders with nothing in them. A click picks a folder, which filters to what it holds (Shift+click adds one): it is marked at once, and the panel is filtered half a second later, once no second click has come; a double click opens the folder in the panel, and a click on the top block opens the folder above. Either way the charts count again all below it, keeping the boxes and the chosen ranges. The tree returns when Subfolders goes off or the charts close.
- **Commands** act on what is shown. Copies and moves from subfolders all land in the folder of the other panel, and taken names are asked about as usual. Enter on a folder opens it, which ends the filter. Mod+Enter opens the folder of the entry at the cursor, with the cursor on it.
- **Leaving the folder** clears the filter. A refresh, and the one after Mandorla's own work, counts again and keeps the choices.
- **Counting** runs in the background, and the charts fill in as it goes. Links are not followed. Folders that cannot be read are counted and said. It stops at 500,000 entries.

### Settings
A card below the button at the top right. Every choice takes effect at once:
- **Theme:** the same as the operating system (the default), light or dark.
- **Editor:** a program of the user's choice, or the one Mandorla finds.
- **Hidden files:** shown or not, in both panels.
- **Check for updates at start:** on by default.
- **Open with Win+E:** Windows only, and only for the installed or unpacked app. Win+E then brings up Mandorla in place of File Explorer, as does "This PC". It is kept by Windows, in the user's part of the registry, so it needs no administrator and is not in the settings file. The installer offers the same as a checkbox beside the Start menu shortcut, and uninstalling takes it away. Either leaves it alone when another file manager has taken Win+E since.
- **Open folders and drives:** Windows only, and only for the installed app. Folders and drives opened from the desktop, by a double click in File Explorer or by another program then open in Mandorla. Explorer still opens what programs show with "Show in folder", what they start `explorer.exe` for, and places without a path, such as the Recycle Bin. Off by default. It is kept in the user's part of the registry, like Win+E; installing to another folder takes it along, and uninstalling takes it away. The portable zip does not offer it, because folders would no longer open once its own folder is deleted.
- **Default file manager:** Linux only, with the `.deb` or `.rpm`. Folders that the desktop or another program opens, such as with a "Home folder" key, then open in Mandorla. It is set with `gio mime` in the user's own `mimeapps.list`. Switching it off brings back the file manager it replaced. "Show in folder" in browsers asks the desktop's own file manager directly, so it is not affected, and neither is a key that starts a particular file manager by name, such as Meta+E for Dolphin on KDE.

### One window
Starting the app again, by Win+E or otherwise, brings the window that is open to the front, restored if it was minimized, instead of opening a second one. A folder or file given to it, also as a `file:` URI, opens in the active panel, as when typed into the path; a file opens its folder with the cursor on it. Runs with `--snapshot`, `--keys` or `--settings` and builds of the source are not affected.

### Updates
A few seconds after the window opens, the app asks GitHub for its latest release, unless that is switched off in the settings or the app was built from source. If the release is newer, the status bar says so. The copy installed with the Windows installer then updates with one click: it downloads the installer, checks it against the release's `SHA256SUMS`, starts it and closes. The portable zip and the Linux packages open the release's page instead. Nothing is said when GitHub cannot be reached. **Check for updates**, in the palette and on the About card, works either way, and also says when there is nothing newer or what went wrong.

### About
A card below the logo: the version, the story of the app, signed with the logo of DevLambda, which opens [its site](https://devlambda.co.za), links to the project and to what is new, **Check for updates**, and a Bitcoin address for donations, which its button copies. The same story is in `README.md`. Also in the palette.

### Remembered between runs
Both folders, sorting, groups, hidden files, tree widths, the window, favourites, recent folders and commands, servers, and the settings. Of a panel that shows a server, the last folder on this computer is remembered. These are in `%APPDATA%\Mandorla\settings.properties` on Windows and in `~/.config/mandorla/settings.properties` on Linux. Accepted certificates and saved passwords are kept apart, see Servers.

## Keys

`Mod` is Ctrl, or Cmd on a Mac. While typing in a field, only the function keys run commands.

| Keys | Command |
|---|---|
| Tab | Switch panel |
| Enter | Open |
| Shift+Enter | Open with its program, also an archive |
| Mod+Page Down | Look inside as an archive |
| Backspace, Alt+←, Alt+→ | Up, back, forward |
| Back and forward buttons of the mouse | Back, forward, in the panel under the pointer |
| F2, Shift+F6 | Rename |
| F3 | View |
| F4 | Edit |
| F5, Mod+C, Mod+V | Copy to the other panel |
| F6, Mod+X | Move to the other panel |
| F7 | New folder |
| F8, Delete | Delete |
| F9 | Properties |
| F10 | Terminal here |
| F11 | Full screen |
| F12 | Statistics |
| Mod+Shift+F12 | Clear the filter |
| Mod+Enter | Open the folder of the entry at the cursor, in a filtered list |
| F1 | About |
| Mod+Shift+C | Copy path |
| Alt+Enter | Permissions |
| Mod+Z | Undo |
| Space, Insert, right-click (without dragging) | Mark |
| Shift+↑ ↓ Home End | Mark a range |
| Mod+A, Mod+Shift+A, Esc | Mark all, unmark all |
| Mod+I, Num * | Invert marks |
| Drag to the other panel: left button, right button | Copy, move |
| Drag to the red strip | Delete |
| Mod+D | Add or remove favourite |
| Mod+. | Show hidden files |
| Mod+G | Group by type, size, modified date, or not |
| Mod+R | Refresh |
| Mod+L, click beside the path | Type a folder to go to |
| Mod+K | Connect to server |
| Mod+U, Alt+O | Swap panels, same folder in both |
| Mod+Shift+P | Command palette |
| Mod+, | Settings |

Compare has no key; it is in the toolbar and the palette. Disconnect and Copy folder path are in the palette.

## Next

Ideas, not decided: tabs, changing keys, arranging favourites, more kinds of preview, dragging files to and from other programs, synchronizing folders, putting files in archives, opening and editing files on servers.

## Known limits

- Panels refresh after Mandorla's own work. Changes made by other programs show after a refresh (Mod+R).
- On servers: `~/.ssh/config`, SSH agents, jump hosts and codes from a phone are not supported. Key files with a passphrase are skipped, except Mandorla's own and one chosen for the server.
- Over FTP: only passive mode, no proxies and no client certificates. Encryption uses TLS 1.2, so a server that insists on 1.3 is refused. A server that allows a single connection cannot copy within itself. A computer that is open over both SFTP and FTP counts as two, so moving a file onto itself that way is not noticed.
- Saving passwords on Linux needs the `secret-tool` command, which the packages bring in, and a desktop with a keyring.
- Upgrading or uninstalling clears the whole installation folder, so it must not hold anything else.
- On Linux it was tried on Ubuntu, Debian and Fedora without a desktop, so its window frame there is unchecked. The `.tar.gz` needs GTK 3 to be installed; the packages bring it in.
- On a Mac it is untested, and there is no installer.
