# Mandorla Project Guide

## Java Code Conventions

This project uses **Checkstyle** to enforce Java conventions. The configuration is defined in `checkstyle.xml` at the project root.

### Key conventions:
- **Indentation**: 3 spaces (not 4)
- **Line length**: Maximum 120 characters
- **Null-safe comparisons**: Use `EqualsAvoidNull` pattern for equals checks
- **Modifier order**: Follow standard Java conventions (public/private, static, final, etc.)
- **Braces**: Required for loops (but single-line statements allowed)
- **One-line `if`**: an `if` without `else` whose block is a single one-line statement goes on one line without braces (`if (done) return;`), provided it fits in 120 characters. The same goes for `if`/`else`, one line per branch, if every branch is such a statement; otherwise all branches keep their braces
- **Ternary expressions**: the whole expression on a single line, and never one inside another. Where that does not fit in 120 characters, use `if` statements
- **Streams**: end the line after the call that gives the stream (`.stream()`, `Arrays.stream(x)`, `text.lines()`), and put every further call on a line of its own, indented by 6 from the line the chain starts on, even if there is only one. As an argument, the chain starts on a new line too. Do not put a chain in an `if` or loop header, a one-line `if`, a ternary, or the middle of `+` or `&&`: name its result first
  ```java
  long bytes = entries.stream()
        .filter(e -> !e.directory())
        .mapToLong(FileEntry::size)
        .sum();
  ```
- **Array type style**: Use `int[]` not `int []`
- **Lambda expressions**: Block-bodied lambdas should not be used as direct method/constructor arguments—extract to a variable or use expression lambdas instead

Checkstyle will validate these rules automatically in your IDE and build process.

### Comments
- **Markdown doc comments** (JEP 467, Java 23+): write documentation comments with `///`, never `/** ... */`.
- **Only when needed:** comment only what the code can't say: a non-obvious reason, a constraint, a workaround, a surprising edge case.
- **No restating names:** never write a comment that repeats the name or signature. `CopyCommand` needs no "command that copies files"; a getter needs no "returns the X".
- **No filler:** no Javadoc on every public member, no `@param`/`@return` lines that restate the parameter name.

## Build and run
- `./mvnw verify`: build, Checkstyle and tests (the UI layout test needs a display).
- `./mvnw install` then `./mvnw -pl mandorla-app javafx:run`: start the app.
- To see the window without a person: `-Djavafx.args="--left=DIR --right=DIR --theme=dark --active=right --snapshot=out.png"` renders it to a PNG and exits. Add `--keys=F7,=name,ENTER` (no spaces) to press keys first; `=` types text, `@x:y` clicks, `@x:y>x:y` drags and `!x:y` right-clicks, in pixels of the window; the snapshot shows a menu that is open. These act on real files: use a throwaway folder. Such runs ignore the user's saved settings; pass `--settings=FILE` to test them. With servers, pass `--ssh=DIR` so that the user's `~/.ssh` is left alone; accepted FTP certificates go there too, and saved passwords are not used; how to start a test server is in `mandorla-sftp/src/test/openssh/Containerfile` and `mandorla-ftp/src/test/servers/Containerfile`. Add `--version=1.0.0` to make the app take itself for an older version; `--keys=Mod+Shift+P,=updates,ENTER,UNDEFINED,UNDEFINED` then checks GitHub (`UNDEFINED` only waits).
- `java packaging/Screenshots.java`: renders the pictures of the README into `docs/images` from sample folders it builds and removes (on Windows it needs the drive `X:` free). Run it after a change to the look, and look at each picture before committing.
- `java packaging/BuildInstaller.java`: the Windows installer; with `linux` added, the Linux packages (needs Podman).
- Architecture and its replaceable parts: `docs/ARCHITECTURE.md`. Visual design: `docs/design/`.
