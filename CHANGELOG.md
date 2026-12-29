# Release notes

What changes for the people who use Mandorla Commander, the latest version first. The section of a version becomes the text of its release on GitHub.

## 1.11.0

- **Open folders and drives** in Mandorla Commander on Windows: switch it on in the settings, and those you open from the desktop, in File Explorer or from other programs come to Mandorla. "Show in folder" in browsers still opens File Explorer. It needs the installed version; uninstalling gives folders back to File Explorer.
- A folder given when starting Mandorla Commander on Windows now opens whatever script its name is in, such as Greek or Japanese.
- The About card links to the site of DevLambda, with its logo.

## 1.10.0

- **Choose a key file for a server:** when you connect over SFTP, you can now pick any key file, whatever its name and folder, with or without a passphrase. Mandorla remembers it for that server.

## 1.9.0

- **FTP servers** open in a panel like a drive, as SFTP servers do: press Ctrl+K and type `ftp://user@host`, or `ftps://user@host` for a server that is encrypted from the start. `ftp://host` signs in as everybody. View, copy and move both ways, rename, delete, undo and change permissions.
- **Encrypted wherever possible:** with FTP, Mandorla uses encryption if the server has it, and asks before it sends a password without. A certificate that is not publicly trusted is shown once for you to accept, and a changed one is refused.
- **Saved passwords:** after signing in to an FTP server, Mandorla offers to save the password with the other passwords of your system: in the Credential Manager on Windows, in the keyring on Linux. Forgetting the server removes it.

## 1.8.0

- **Statistics stay smooth in very large folders:** with Subfolders on, counting now runs in the background, so the window keeps responding, and the count itself ends much sooner. A double click on a block opens the folder even while the counting goes on. A single click marks the block at once and filters the panel half a second later.

## 1.7.0

- **Archives open like folders:** Enter goes into zip, jar, 7z, tar, tar.gz, tar.bz2 and tar.xz files, and Backspace comes back out. Inside, you can view files, copy them out, open them in their programs, count them in the statistics and see their properties. Archives are read only for now: nothing in them can be changed, and the footer says so. Ctrl+Page Down looks inside other files that are archives underneath, such as a .docx or .epub, and Shift+Enter opens an archive in its program as before.
- **Icons for each kind of file:** pictures, videos, music, archives, documents, spreadsheets, presentations, PDFs, code, text and programs each have their own sign, in the panels, the palette, the preview and the properties.
- **Groups:** Ctrl+G puts headers in the panel: by type, by size from empty to gigantic, or by modified date from today to earlier years, and once more back to none. The button above the icons, or a right-click on a column title, offers each too, as does the palette; the button turns blue while the panel is grouped. A right-click on a column title also sorts by it. The sort still orders the files within each group, and the panel remembers its grouping.

## 1.6.0

- **Open folders from the statistics:** double-click a folder in the blocks that stand in for the folder tree, and the panel opens it, while the charts count again everything below it. What you typed in the boxes and chose on the charts stays, so you can narrow down one folder at a time. A click on the top block goes back up.

## 1.5.0

- **Statistics** with F12, in the other panel like the preview: charts of the folder by size, type, the times it was modified, created and accessed, and with subfolders, how deep it lies. Drag along a chart to keep only what lies in that range; the panel then lists only those files, and every other chart counts again what is left. Shift+drag adds a range, a click beside the ranges clears them, and on Type a click picks a type. Drag the ⋮⋮ before a chart to move it up or down.
- **Find by name or extension:** the Name box keeps the files whose names hold what you type (`*` and `?` work too), the Extensions box those with the extensions you list, such as `jpg png`.
- **Subfolders:** one click and the charts take in everything below the folder, and the panel lists what matches from every level, each with its folder before the name. Each folder then shows the size of everything in it, so sorting by size, or keeping only folders on the Type chart, shows where the space goes. The folder tree gives its place to blocks of the folders, sized by what they hold; click one to keep only what is in it, double-click to look inside. Ctrl+Enter opens the folder of the file at the cursor.
- A bar above the list says how many files are shown of how many, and why. Its ×, or Ctrl+Shift+F12, shows everything again, as does leaving the folder.
- The **portable zip** for Windows also holds `Mandorla Commander.cmd`. If Windows will not run `Mandorla Commander.exe`, because it is not signed, start the app with the script instead: it uses the Java that comes with the app, which is signed.

## 1.4.0

- **Drag files** to the other panel: with the left mouse button to copy, with the right button to move. While you drag, a red strip at the bottom of the panel deletes what you drop on it, after the usual question. Esc stops a drag.
- **Invert marks** with Ctrl+I, the `*` key of the number pad, or its button above View: what was marked is unmarked and the rest is marked.
- A right-click still marks, but now when the button is let go, so that a right drag can move instead.

## 1.3.0

- **One window:** starting Mandorla Commander again brings the open window to the front.
- **Win+E** can open Mandorla Commander in place of File Explorer: switch it on in the settings, or tick it in the installer.
- **Default file manager** on Linux: switch it on in the settings, and folders that the desktop or other programs open come to Mandorla Commander.
- A folder or file given when starting Mandorla Commander opens in the active panel.

## 1.2.0

- **Updates:** at start, Mandorla Commander asks GitHub whether there is a newer version, and says so in the status bar. If you used the Windows installer, one click downloads the new installer, checks it and starts it. Otherwise the click opens the release page. Switch it off in the settings; **Check for updates** in the palette and on the About card works either way.
- **Type a folder** to go to: Ctrl+L, or click beside the path. A relative path starts from the folder shown, and a file opens its folder with the cursor on it.
- Clicking the path of the other panel now makes that panel the active one.

## 1.1.1

- A **portable zip** for Windows: unpack it anywhere and run `Mandorla Commander.exe`, without installing. The settings are kept in the same place as with the installer.

## 1.1.0

- **Properties** with F9, in the other panel like the preview: size, times, owner, permissions or attributes, and what a folder holds. Several marked files get a summary. Attributes and the modified time can be changed there, and undone.
- **Terminal** in the folder of the active panel with F10.
- **Copy the path** of the marked files with Ctrl+Shift+C, or of a panel's folder with the button beside its path.
- **Full screen** with F11, or with the button beside the window buttons.
- A **right-click** marks a file or takes the mark away.
- **About** opens with F1.

## 1.0.0

The first public release.

- **Two panels** with a folder tree on each side. One is active, the other is the target of copy and move.
- **Copy, move, rename, new folder and delete**, in the background and with progress. Nothing is overwritten without asking.
- **Undo** for copy, move, rename, new folder and permissions.
- **Command palette** for commands, favourite and recent folders, and files.
- **View** text and pictures in the other panel, and **compare** two folders.
- **Servers** over SFTP, opened in a panel like a drive. Mandorla can set up a key file, so that you type the password only once.
- **Unix permissions**, owner and group, on servers and on Linux.
- **Light and dark** theme.
- Installers for **Windows** and **Linux**.

Good to know:

- The Windows installer is not signed, so Windows may warn about an unknown publisher.
- Deleting on a server is permanent.
- On Linux it has been tested automatically, but hardly on real desktops yet. Reports are welcome.
