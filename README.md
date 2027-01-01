# Mandorla Commander

A dual-panel file manager: copy or move files from one side to the other and vice versa, with a mouse drag or just the keyboard. Free and open source, for Windows and Linux.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/dark.png">
  <img alt="Two panels side by side: a projects folder with two invoices marked, and a backup folder, each file with the icon of its kind. Between them a toolbar, and on each side a folder tree" src="docs/images/light.png">
</picture>

## The story

*Mandorla* is Italian for almond. It is the shape you get where two circles overlap. In old church art it frames holy figures, and many see in it the place where heaven and earth meet. Here the two circles are two folders, side by side, and the work happens in between: you copy, move and compare from one to the other.

*Dewald Pretorius, [DevLambda](https://devlambda.co.za)*

## What it does

- **Two panels, one direction.** One panel is active, the other is the target. Copy and move always go across.
- **Keyboard first, mouse welcome.** F5 copies, F6 moves, Tab switches sides. Ctrl+Shift+P finds any command, folder or file. Or drag files across: the left mouse button copies, the right one moves, and the red strip that appears below deletes.
- **Careful with your files.** Nothing is overwritten without asking, deleting goes to the Recycle Bin, and Ctrl+Z takes back a copy, move or rename.
- **A look before you open.** F3 shows text and pictures in the other panel, F9 the properties: size, times, owner, permissions and attributes. Compare marks what is missing or older on either side.
- **Archives as folders.** Enter goes into zip, 7z and tar files, and Backspace comes back out. View, copy out and open what is inside; archives are read only for now.
- **Groups.** Ctrl+G puts headers in the panel, by type, by size or by date, as Explorer does. Each file has the icon of its kind.
- **Find by the numbers.** F12 charts the folder, and everything below it, by size, type, age and depth. Drag across a chart, or type a name or extension, and the panel shows only what matches.
- **Servers as if they were drives.** Press Ctrl+K and type `user@host` to open a Linux or Unix machine over SFTP, the file service of SSH, or `ftp://user@host` for FTP, encrypted wherever the server can do that.
- **Unix permissions.** See and change mode, owner and group, on servers and on Linux.
- **At home on your system.** On Windows it can take the place of File Explorer for Win+E, folders and drives; on Linux it can be the default file manager. It tells you when a new version is out.
- **Light and dark**, following your system.

All features and keys are in [docs/DESIGN.md](docs/DESIGN.md), and what changed in each version is in [CHANGELOG.md](CHANGELOG.md).

## Statistics: find files by size, type and age

Press F12 and the other panel shows charts of the active folder: how its files spread over size, type, and the times they were modified, created and accessed. Switch on **Subfolders** to take in everything below the folder, and the charts gain how deep each file lies.

The charts are also the search. Drag across one to keep a range, such as photos from the last year, or type a name or an extension in the boxes above them. The panel then lists only what matches, from every level, each file with its folder before the name. Every other chart counts again what is left, so you see at once how big, what kind and how old those files are. The folder tree turns into blocks of the folders, sized by what they hold: click one to keep only what is inside it.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/statistics-dark.png">
  <img alt="The statistics of a photos folder with its subfolders: jpg files modified between 3 weeks and 14 months ago are kept, 122 of 535. The panel lists them with their folders, the charts of size, type, created, accessed and depth count only those, and in place of the folder tree, blocks show that most lie in 2026, in Kyoto" src="docs/images/statistics-light.png">
</picture>

## Archives and groups

Zip, 7z and tar files (also .tar.gz, .tar.bz2 and .tar.xz) open like folders, as in File Explorer. The path runs through the archive, the files inside can be viewed, copied out, opened, and counted by the statistics, and the footer reminds you that the archive is read only. Ctrl+Page Down looks into other files that are zips underneath, such as a .docx or .epub.

Ctrl+G sorts a panel under headers: by type, by size from tiny to gigantic, or by date from today to earlier years. The sort still orders the files within each group.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/archive-dark.png">
  <img alt="On the left a projects folder grouped by type, under the headers Folders, Pictures, Videos, Archives, Documents, Spreadsheets, PDF, Code and Text. On the right the inside of the archive Documents 2025.zip, with its folders Invoices, Reports and Taxes and three files, and Read-only archive in the footer" src="docs/images/archive-light.png">
</picture>

## Install

Download the file for your system from [Releases](https://github.com/3venthorizon/mandorla/releases). Java comes with it.

| System | File | How |
|---|---|---|
| Windows | `.exe` | Run it. Windows may warn about an unknown publisher, because the installer is not signed: choose **More info**, then **Run anyway**. |
| Windows, without installing | `-portable.zip` | Unpack it anywhere, for example on a USB stick, and run `Mandorla Commander.exe` in the folder. If Windows will not run it, because it is not signed, run `Mandorla Commander.cmd` instead: it starts the app with the Java that comes with it, which is signed. To update, replace the folder. The settings are kept in `%APPDATA%\Mandorla`, as with the installer. |
| Debian, Ubuntu | `.deb` | `sudo apt install ./mandorla_*.deb` |
| Fedora | `.rpm` | `sudo dnf install ./mandorla-*.rpm` |
| Other Linux | `.tar.gz` | Unpack it and run `mandorla/bin/mandorla`. It needs GTK 3. |

`SHA256SUMS` in each release lets you check that a download is complete and unchanged. There is no version for the Mac.

## Build it yourself

You need JDK 25.

```
./mvnw install
./mvnw -pl mandorla-app javafx:run
```

How it is put together is in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). Found a bug or miss something? [Open an issue](https://github.com/3venthorizon/mandorla/issues).

## Support it

Mandorla Commander is free. If it is useful to you, a donation helps me to keep going:

| | |
|---|---|
| Bitcoin (BTC) | `bc1qp729g02ctal8d4t7zdaeurraqeuxy3dw6eevex` |

## License

[MIT](LICENSE). The licenses of the libraries it uses come with the installers.
