# AnimatorFX IntelliJ plugin

The companion plugin supports IntelliJ IDEA 2026.1 and later on macOS ARM64, macOS x64,
Windows x64 and Linux x64. It opens local `.afx` files in a read-only tab with metadata,
validation and a time-zero preview. **Open in AnimatorFX** launches the bundled desktop editor.
Select **Settings | Tools | AnimatorFX** to use an installed editor executable instead.
Choose **File | New | AnimatorFX Animation** or **AnimatorFX Animation** in the Project view
context menu to create an empty `.afx` file in the selected folder and open it in the desktop editor.

The plugin creates new default animations but does not edit existing ones; saving and undo remain
in the desktop editor. It refreshes the tab when IntelliJ detects a file change. An editor started
separately can still conflict with another editor on the same file. The bundled editor uses its
own persistent session and recovery directory and prevents concurrent use of that session.

Preview uses the automation CLI. Video layers are unsupported, slots do not have application
bindings, and rendering needs a working JavaFX graphics environment. A failed preview does not
prevent external editing. Project-aware FXML import is not included.

## Building a native plugin

Build each variant on its matching OS and CPU with a JDK 27, Python 3 and the Maven wrapper.
The plugin Gradle wrapper downloads the IntelliJ SDK. The native payload embeds that JDK,
JavaFX, the editor, the automation CLI, and their license notices; it needs no installed Java
or network connection to run.

From the repository root, build and test the project, then assemble the existing editor payload:

```sh
./mvnw clean install
./mvnw -Pjdeploy -pl animatorfx-editor,animatorfx-automation -am package
./mvnw -pl animatorfx-editor -am dependency:copy-dependencies \
  -DincludeGroupIds=org.openjfx -DincludeScope=runtime \
  -DoutputDirectory="$PWD/animatorfx-editor/target/intellij-javafx"
```

The editor also needs `javafx-swing`, which is not guaranteed to be in its Maven dependency
tree. Copy its platform-specific artifact to the same directory, replacing `mac-aarch64` with
the classifier for the target in the table below:

```sh
./mvnw -pl animatorfx-editor org.apache.maven.plugins:maven-dependency-plugin:3.11.0:copy \
  -Dartifact=org.openjfx:javafx-swing:27.0.1.1:jar:mac-aarch64 \
  -DoutputDirectory="$PWD/animatorfx-editor/target/intellij-javafx"
```

Then assemble the payload and build the matching plugin archive. For example, on macOS ARM64:

```sh
python3 animatorfx-intellij/tools/assemble_payload.py \
  --variant mac-arm64 --jdk "$JAVA_HOME" --editor animatorfx-editor/target/jdeploy \
  --javafx animatorfx-editor/target/intellij-javafx \
  --cli animatorfx-automation/target/animatorfx-automation-1.0-SNAPSHOT-cli.zip \
  --output animatorfx-intellij/native/mac-arm64
cd animatorfx-intellij
./gradlew buildPluginVariants_mac_arm64
python3 tools/verify_archive.py mac-arm64 build/distributions/animatorfx-intellij-1.0-SNAPSHOT-mac-arm64.zip
```

| Target | Variant | JavaFX classifier | Gradle task suffix |
|---|---|---|---|
| macOS Apple Silicon | `mac-arm64` | `mac-aarch64` | `mac_arm64` |
| macOS Intel | `mac-x86_64` | `mac` | `mac_x86_64` |
| Windows x64 | `windows-x86_64` | `win` | `windows_x86_64` |
| Linux x64 | `linux-x86_64` | `linux` | `linux_x86_64` |

On Windows use `mvnw.cmd`, `gradlew.bat`, `python`, and the appropriate PowerShell or Command
Prompt path syntax. The assembler refuses an existing output directory and checks the JDK
platform, version and JavaFX classifiers. Rebuild into a fresh output directory when inputs change.
Move the previous `native/<variant>` directory aside before reassembling that variant.
Do not distribute the generic `buildPlugin` output: it has no native runtime. Only the four
named native variant archives are supported.

Install the matching archive from **Settings | Plugins | Install Plugin from Disk**. No command
in these instructions publishes it.

## Plugin development

From this directory, run `./gradlew test` and `python3 -m unittest discover -s tools/tests`.
After assembling the host payload, `./gradlew test -PnativeIntegration --tests '*AfxBundledIntegrationTest'`
exercises a real sample through the bundled CLI, and `./gradlew runIde` starts an isolated
IntelliJ sandbox. `./gradlew verifyPlugin` checks the current 2026.1 target SDK.
