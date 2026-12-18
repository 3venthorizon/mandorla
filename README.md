# Mandorla Commander

A file manager with two panels, for people who like their tools quiet. Free and open source, for Windows and Linux.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/dark.png">
  <img alt="Two panels side by side, with a toolbar between them and a folder tree on each side" src="docs/images/light.png">
</picture>

## The story

*Mandorla* is Italian for almond. It is the shape you get where two circles overlap. In old church art it frames holy figures, and many see in it the place where heaven and earth meet. Here the two circles are two folders, side by side, and the work happens in between: you copy, move and compare from one to the other.

*Dewald Pretorius, DevLambda*

## What it does

- **Two panels, one direction.** One panel is active, the other is the target. Copy and move always go across.
- **Keyboard first, mouse welcome.** F5 copies, F6 moves, Tab switches sides. Ctrl+Shift+P finds any command, folder or file.
- **Careful with your files.** Nothing is overwritten without asking, deleting goes to the Recycle Bin, and Ctrl+Z takes back a copy, move or rename.
- **Servers as if they were drives.** Press Ctrl+K and type `user@host` to open a Linux or Unix machine over SFTP, the file service of SSH.
- **Unix permissions.** See and change mode, owner and group, on servers and on Linux.
- **Light and dark**, following your system.

All features and keys are in [docs/DESIGN.md](docs/DESIGN.md), and what changed in each version is in [CHANGELOG.md](CHANGELOG.md).

## Install

Download the file for your system from [Releases](https://github.com/3venthorizon/mandorla/releases). Java comes with it.

| System | File | How |
|---|---|---|
| Windows | `.exe` | Run it. Windows may warn about an unknown publisher, because the installer is not signed: choose **More info**, then **Run anyway**. |
| Windows, without installing | `-portable.zip` | Unpack it anywhere, for example on a USB stick, and run `Mandorla Commander.exe` in the folder. To update, replace the folder. The settings are kept in `%APPDATA%\Mandorla`, as with the installer. |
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
