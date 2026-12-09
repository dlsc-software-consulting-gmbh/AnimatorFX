# IntelliJ companion plugin

## Goal and scope

Provide an IntelliJ IDEA 2026.1+ plugin that makes AnimatorFX files discoverable and inspectable
in a project while retaining the existing desktop editor. The first release recognizes `.afx`
files, displays metadata, validation and a time-zero preview in an editor tab, and offers an
action to open the file in AnimatorFX. The plugin does not edit animation files.

Code generation, IDE inspections of Java references, live playback and embedding the JavaFX
editor in the IDE are outside this release. Project-aware FXML import is also a separate
follow-up: it would require resolving a module's compiled classes, dependencies and resources,
handling JavaFX compatibility and explicitly trusting code execution. The current importer
removes controllers and their handlers and does not accept a project classpath.

## Architecture

Add a separate Gradle-based IntelliJ Platform plugin project in this repository. It runs in the
IDE's JVM and launches the existing AnimatorFX editor as a separate process. The user can choose
either a configured, independently installed editor or the editor bundled with the plugin.
The installed editor is not updated or modified by the plugin.

The bundled distribution contains the editor, the automation CLI, a compatible Java 27 runtime,
JavaFX and required native libraries. Ship platform-specific plugin variants for macOS ARM64,
macOS x64, Windows x64 and Linux x64 using IntelliJ Platform Gradle Plugin native variants.
The current jDeploy release installers are not themselves a ready-to-use bundled payload; build
and package appropriate runtime payloads, with dependency licenses and notices, for each variant.
Plugin updates update the bundled copy independently of an installed copy.
The Gradle plugin enables six variant targets, including two unsupported by this release; build
and publish only the four explicitly supported variants, and never publish an empty variant.

The plugin must work offline after installation. An unsupported platform, missing or broken
runtime, or unavailable installed editor must produce a clear diagnostic rather than an
unhandled failure. Do not silently download or install executables.

## File tab and operations

Register `.afx` as an AnimatorFX file type with an icon and a custom file editor. On opening a
local file, asynchronously run the bundled automation CLI to inspect and validate it, and render
one frame at time zero. Display useful document metadata and the preview alongside an action to
open the file in the selected editor. Validation diagnostics must be distinguishable from
tool-launch failures.

Rendering uses the CLI's actual capabilities: it requires a working graphics environment,
does not support video layers, and cannot populate application-provided slots. If rendering
fails or is unsupported, explain why without hiding metadata, validation or the external
editing action. Preserve CLI resource limits; do not extract or process archives using an
unbounded alternative merely to make preview work.

Refresh IntelliJ's virtual file state as appropriate and re-run inspection and preview when the
file changes. Cancel or ignore obsolete requests so an older result cannot replace a newer one.
Use temporary output files for rendering and clean them up after use, including on failure or
editor-tab disposal. Never block the IDE event-dispatch thread with process execution or I/O.

## Editor launch and safety

Provide a setting for bundled versus installed editor and, for the latter, its executable path.
Pass the selected file as an argument without shell interpolation. Report missing executables,
launch failures and unsupported configurations with actionable messages.

The existing editor does not expose a documented single-instance open-file protocol. Allow at
most one plugin-managed editor process at a time in an IDE instance; if it is still running,
explain that it must be closed before opening another file through the plugin. Do not kill an
editor when an IntelliJ tab or project closes. Independently launched editor instances are not
under plugin control and can still overwrite each other's changes; the plugin must not claim
to merge or prevent all conflicts.

Bundled editor sessions must use durable, isolated configuration and recovery storage and must
not share a writable session directory with a separately installed editor. Preserve recovery
data across launches and IDE restarts. The installed editor retains its normal session behavior.
Because the plugin only reads `.afx` files, undo and save remain entirely in AnimatorFX.

## Verification

Test file-type registration, editor-tab states, CLI output and error handling, stale-result
suppression, refresh behavior, temporary-file cleanup, editor selection and process-launch
guards. Use fake processes and temporary project/session directories in automated tests; do not
invoke AI services. Verify real inspection, validation, preview and external editing with a
sample animation in a sandboxed IntelliJ instance. Verify the four variant archives contain the
correct runtime and notices; smoke-test each on its target platform when available and explicitly
report platforms that could not be exercised.
