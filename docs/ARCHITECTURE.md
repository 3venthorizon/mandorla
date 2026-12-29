# Mandorla – Architecture

Goal: every part that is likely to change (where files come from, how they look, which icons, which commands exist, which view shows a panel) can be replaced without touching the rest.

What the app does is in `DESIGN.md`, how it looks in `UI-DESIGN.md`.

## Modules

```
mandorla-core     models, file access, commands; no JavaFX, no OS code
mandorla-ui       JavaFX views, icons, themes (CSS); depends on core
mandorla-sftp     servers over SFTP, with Apache MINA SSHD; depends on core
mandorla-ftp      servers over FTP and FTPS, with Apache Commons Net; depends on core
mandorla-archive  zip, 7z and tar archives, with Apache Commons Compress; depends on core
mandorla-app      main(): the composition root that picks every implementation
```

Dependencies point one way: `app → ui → core`, `app → sftp → core`, `app → ftp → core` and `app → archive → core`. Core is tested without a toolkit, on in-memory file systems (jimfs).

## Replaceable parts (the seams)

| Seam | Contract | Current implementation | Typical replacement |
|---|---|---|---|
| Where entries come from | `core.fs.FileSource`; it also tells whether a path is on another computer, in an archive (`container`) or read only | `FileSources`, which picks the source by the file system of a path: `NioFileSource` for this computer, `sftp.RemoteFileSource` per server, and the one a `SourcedFileSystem` brings along, as each archive does | test source |
| Archives | `core.fs.Archives` opens an archive file as a file system and takes single files out of one; `PanelModel` goes into and out of archives, also along a typed path | `archive.CompressArchives`; `Archives.NONE` opens nothing | writing into archives, more formats |
| Servers | `core.server.Servers` connects, asking through `SignIn`; there is one per `Protocol`. `KeySetup` puts a key file in place of the password. A key file that the user chose comes through `SignIn` too; `ServerCommands` remembers it | `sftp.SftpServers` and `ftp.FtpServers`; `core.server.ServerCommands` holds the dialogue with the user | another protocol |
| Saved passwords | `core.server.Passwords`, asked by `ServerCommands` before the user is, so the protocols know nothing about it; not used for SFTP, which has key files | `app.WindowsPasswords` (Credential Manager), `app.LinuxPasswords` (the `secret-tool` command); `Passwords.NONE` where there is no place, and in scripted runs | the keychain of macOS |
| Mode, owner and group | `core.fs.AttributeEditor` changes them; `FileSource` lists them in `FileEntry.unix`, empty where there are none | `NioAttributeEditor` (the `unix` view of the JDK) | – |
| Opening a file | `core.fs.FileOpener` | `ToolCommands.opener`, which uses `core.tools.Tools` and reports failures | "open with" |
| Default program, editor and terminal | `core.tools.Tools` | `app.DesktopTools` (`app.WindowsShell` opens like Explorer; the one chosen in the settings, else VS Code, else Notepad; Windows Terminal; on Linux the first usual editor and terminal found) | an internal editor |
| Preview of a file | `core.preview.Previewer` → `Preview` (text, picture, folder, none) | `FilePreviewer`; shown by `ui.view.PreviewView` | more kinds, such as PDF |
| Properties of files | `core.properties.PropertyReader` → `FileProperties`, or a `Summary` of several; `FolderTotals` counts what folders hold | `NioPropertyReader` (whatever views the file system offers); shown by `ui.view.PropertiesView`, which shares the place of the preview through `OppositePane` | more details, such as the version of a program |
| Statistics and filter of a folder | `core.stats.Survey` walks everything below a folder on `io` and hands it over in batches. Each chart is a `Dimension`: `SizeDimension` and `AgeDimension` (logarithmic, the age from an injected `Clock`) with a place for no value, `TypeDimension` and `DepthDimension` with one column per point. `Statistics` holds the boxes, the picked columns and folders, counts each dimension over what the others keep, and sets a `PanelFilter` on its `PanelModel`. The counting itself is `Counted`, which works on snapshots on `io` (at once for few entries); `Icicle` sizes the folders below it | `ui.view.StatisticsView`, with a `DimensionChart` per dimension, through `OppositePane`; `ui.view.IcicleView` in the place of the side's `FolderTree` | more dimensions, such as owner or permissions |
| Background work and UI-thread hand-off | `java.util.concurrent.Executor` ×2, injected | virtual threads, `Platform::runLater` | direct executors in tests |
| Order of entries | `core.panel.Sort` → `Comparator<FileEntry>`; `core.panel.Grouping` puts them under headers, before the sort, and `PanelModel.groups()` tells where each group starts | name (natural), size, modified; folders first. Groups by `FileKind`, size or date (from an injected `Clock`); `ui.view.PanelView` shows each as a `Row.Header` | user-defined orders and groups |
| What the user can do | `core.command.Command` in a `CommandRegistry` | `DefaultCommands` | plugins, user keymaps |
| What the command palette finds | `core.palette.PaletteSource`, searched by `Palette` | `CommandItems` (every enabled command), `FolderItems` (favourite and recent, from `core.panel.Places`), `FileItems` (the active panel) | deep search |
| Copy, move, delete, rename | `core.operation.Job` run by `OperationService` | `Transfer` (NIO) | another engine, more job kinds |
| Undo | `core.operation.Step`: each job records what it really did, in order | `UndoCommand` keeps the last 50 jobs until the app closes; `MoveBack` takes moves, changed attributes and properties (`PropertyChanger`) back, `CopiesToRemove` picks the copies that may go (unchanged, original still there) | redo, undo after a restart |
| Questions to the user | `core.operation.Prompts` | `ui.view.InlinePrompts` (a card over the panel) | fixed answers in tests |
| Trash | `core.operation.Trash`; must fail rather than delete permanently, and says beforehand what it cannot take (that is offered as permanent deletion) | `app.DesktopTrash`, guarded on Windows by `app.RecycleBin`; on Linux `app.GioTrash`, which uses the `gio` command; `LocalTrash` keeps files on servers away from it | another OS trash |
| Updates | `core.update.Updates` reads the latest release through a `Fetcher` and compares its `Version`; `Installation` says whether this copy can install the next one itself | `HttpFetcher` (the JDK's `HttpClient`) on GitHub's releases API; `ui.view.UpdateNotice` in the status bar; `app.Main` detects the installation and starts the installer | another release feed, a fake `Fetcher` in tests |
| Remembered state | `core.settings.Settings` (records) in a `SettingsStore` | `PropertiesStore`; `app.Session` restores and saves | JSON, registry |
| Choices the system keeps | `core.settings.SystemChoice`, read anew each time | `app.ExplorerKey`: whether Win+E opens the app (Windows, packaged app only); `app.ExplorerFolders`: whether folders and drives open in it (Windows, installer only); `app.DefaultFileManager`: whether the app opens folders (Linux, `.deb` and `.rpm`, through `gio mime`, as `xdg-mime` reads the choice back wrongly outside some desktops); `ui.view.SettingsView` shows each as a switch | others, such as starting with Windows |
| One copy at a time | – | `app.SingleInstance`, claimed by `app.Launcher` before JavaFX starts: a lock file in the settings folder, and a Unix domain socket beside it on which a later copy asks the first to come forward and open the path it was given | – |
| Keys | `core.command.KeyChord` (toolkit-free) | parsed from `"Mod+Shift+P"` | keymap file |
| Icons | `ui.icon.IconSet` | `LineIcons` (stroke icons from the mockup) | another icon set |
| Look | CSS: `base.css` (rules) + `light.css` / `dark.css` (colour tokens only) | `ui.Theme` follows the choice in `core.settings.Preferences`, by default the OS colour scheme | more themes |
| Window frame and title bar | `ui.WindowFrame` | the JavaFX 25 preview of `StageStyle.EXTENDED`: native buttons over our own top bar | an ordinary title bar |
| Each region of the window | a `ui.View` (`Node node()`) built from models | `PanelView`, `FolderTree`, `CenterToolbar`, … | another view of the same model |

Rules that keep these seams clean:
- **Models know nothing about views.** `PanelModel` and `Workspace` publish changes through small listener interfaces; any number of views can watch them.
- **Views know nothing about each other.** They talk through the models (for example, the tree navigates the panel's model, and the panel's view reacts).
- **Only `app` constructs implementations.** Everything else receives its collaborators through constructors.
- **Records for data** (`FileEntry`, `Sort`, `KeyChord`, `Command`). They carry no behaviour that depends on the UI.
- **Styling never lives in Java.** Views set style classes and pseudo-classes (`active`, `marked`, `selected`); colours, sizes and corners live in CSS.

## Layout

`left tree | left panel | centre toolbar | right panel | right tree`, top bar above, status bar below.

While the statistics look into subfolders, the active side's tree gives its place to an icicle of the same width.

The active panel's 3px frame is always reserved (the inactive panel has a frame in its own background colour), so switching sides changes colours only, never layout.

## Threads

Listing a folder runs on the injected I/O executor (virtual threads). Results are applied on the UI executor. A generation counter drops results that arrive after a newer request.

The statistics count on the I/O executor as well, one calculation at a time. What is asked for meanwhile is merged into the next one, and while a walk goes on the charts rest between calculations, for longer the longer they take. Only sorting and filtering the panel's list still runs on the UI thread.

Reading the free space can be slow too, so `PanelModel` does it together with the listing.

## Servers

A server is an NIO `FileSystem` (`sftp.RemoteFileSystem`), so `Transfer`, `Deletion`, undo, the preview and `NioAttributeEditor` work on it without knowing. It is our own rather than the one of MINA SSHD, whose paths fail when those of two servers are compared, do not resolve links, know no free space, and end with their connection.

- `RemoteFileSystem` stays the same object for a server while the app runs, whatever happens to the connection. Paths in the undo list therefore stay valid. Before each request `Connection` signs in again if the connection was lost.
- SFTP reports nearly every problem as "failure". `RemoteProvider` looks closer, and throws the exception that NIO prescribes.
- Moving needs the `posix-rename` extension of OpenSSH. Without it, or between two disks of the server, the file is copied.
- Owner and group come as numbers; their names are read from the line for people that a listing also has. If that line is not as expected, the numbers are shown.
- Names for `chown` are put in single quotes after `--`. Nothing else is ever run on the server.
- MINA SSHD 2 has no module descriptors, which jpackage needs. Ours are in `packaging/modules`, and `BuildInstaller` adds them to copies of the jars. Its Ed25519 needs Bouncy Castle.

## FTP servers

`ftp.FtpFileSystem` is built like `RemoteFileSystem`, and shares the paths with it (`core.fs.UnixPath`). FTP itself makes these differences:

- A connection does one thing at a time. `FtpConnection` keeps up to 4, and fewer when the server refuses more. A request must not start another one inside it.
- Only the last answer of the server tells whether a file arrived, so `close` of an upload and the end of a download wait for it.
- There is no reliable question about one file, so everything comes from the listing of its folder. Listings are kept for 2 seconds, and our own changes noted in them, as `Transfer` asks for each file several times.
- **Links:** some servers show a link to a folder as that folder in `MLSD`, and deleting would then empty the folder behind it. `Listing` therefore puts `LIST` beside it, which shows links. A folder that only `MLSD` tells of may be a link, and is never emptied.
- **TLS sessions:** strict servers refuse a transfer that does not resume the session of the control connection. The JDK looks for a session by the host and port of the socket, so the sockets of `FtpClient` claim the port of the control connection. Only TLS 1.2 is used, because 1.3 resumes only as often as the server handed out tickets. vsftpd gives its tickets of 1.2 a life that the JDK refuses, so `FtpServers` turns those off (`jdk.tls.client.enableSessionTicketExtension`).
- Commons Net lets line breaks through into commands. `FtpClient.sendCommand` refuses them, as a file name could otherwise contain a command.
- `RealFtpTest` runs against vsftpd and ProFTPD; how to start them is in `mandorla-ftp/src/test/servers/Containerfile`.

## Archives

An archive is a read-only NIO `FileSystem` (`archive.ArchiveFileSystem`), as a server is, so `Transfer`, the preview, the properties and the statistics read it without knowing. Every write throws `ReadOnlyFileSystemException`, and the commands that would change something are faded beforehand through `PanelModel.readOnly()`.

- There is one file system per archive file while the app runs, so paths in the history stay valid. It reads the archive again when its size or modified time has changed.
- `ArchiveIndex` is the tree of entries, read once. It adds the folders a zip leaves out, and drops names with `..`, so nothing lies outside the root.
- Zip, 7z and tar are read where they lie. A tar that was compressed is decompressed once to a temporary `.tar`. An archive that is not on this computer's disks, such as one inside another or on a server, is copied there first. `CompressArchives.close` deletes these copies.
- The archive is held open while it is read and closed a few seconds after, so that Windows does not keep it locked. One reader is shared, because reading the entries of a 7z or tar in order is much faster with one; a stream opened while another is open gets its own.
- An absolute path reads as the archive's own path followed by the names inside, so that "Copy path" and typing it back both work. `PanelModel` finds the archive in a typed path by looking for the longest part that is an existing file.
- Commons Compress and the libraries it needs (commons-io, commons-lang3, commons-codec, and xz for .xz and 7z) have module descriptors. The jar of xz has no license notice, so its own is in `packaging/legal/xz`.

## Installer

jpackage only builds for the system it runs on. The last part of the version is the number of commits, so a newer build replaces an installed one.

**Releases:** `.github/workflows/build.yml` tests and builds all installers on every push to master. A pushed tag such as `v1.0.0` also makes a draft release of them, with that section of `CHANGELOG.md` as its text; it is public once published on GitHub. The tag gives the version. Without one it is the version in `pom.xml` with the number of commits at the end, such as 1.0.51: newer than the release 1.0.0 and older than 1.1.0. So raise the middle number for a release, and then in `pom.xml` too.

**Windows:** `java packaging/BuildInstaller.java`, run from the project folder, builds `dist/Mandorla Commander-<version>.exe` with jpackage and WiX 3 (downloaded into `.tools/` the first time). It shows the license, installs for the current user and brings its own Java. The icon is drawn by `packaging/DrawIcon.java`. The license notices of the libraries come from their jars, except for JavaFX, whose jars lack them: those are in `packaging/legal`, and the build stops when they are for another version than the one in `pom.xml`. `packaging/installer.wxi` is what we add to the description that jpackage uses: it offers the folder of the installed version again, and removes the old files before Windows Installer does, which reports an error for each file on some drives. It also handles Win+E, with the checkbox that `BuildInstaller` adds to jpackage's page of shortcuts. The values are those of `app.ExplorerKey`, so a script sets them rather than a component: the app can set them too, and uninstalling must take them away either way. The same goes for the values of `app.ExplorerFolders`, which only the app switches on: the installer points them to the folder it installs to, and removes them when uninstalling, as otherwise no folder would open any more.

**Linux:** `java packaging/BuildInstaller.java linux` builds a `.deb`, an `.rpm` and a `.tar.gz` (x64) into `dist`, in a Podman container described by `packaging/linux/Containerfile`. It works on a copy of the project and runs all tests there too. On Linux itself, the command without `linux` does the same without a container, but needs `fakeroot`, `rpm` and a display. The app goes into `/opt/mandorla`. The container is an older Ubuntu on purpose, because newer systems understand its package names but not the other way round. JavaFX needs GTK 3, which jpackage cannot see, so `BuildInstaller` lists what the packages depend on.
