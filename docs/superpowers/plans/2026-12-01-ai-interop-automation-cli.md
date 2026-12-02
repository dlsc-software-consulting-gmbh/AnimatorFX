# Automation and CLI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver an editor-independent automation module and a distributable CLI that inspect, validate, render and safely edit native animations.

**Architecture:** Add `animatorfx-automation`, depending on model and player but not the editor. Extract the existing layer-editing primitive into the new module while retaining the exported editor APIs as adapters. CLI commands use the same immutable snapshots and edits, and perform an explicit, revision-checked file write only after confirmation; MCP can reuse these services later.

**Tech Stack:** Java 27, JavaFX, Maven, JUnit Jupiter and TestFX/Monocle. JSON parsing and writing use `Json` and `JsonWriter` from the model. The distribution contains platform-specific JavaFX dependencies and requires an installed JDK 27.

**Spec:** `docs/superpowers/specs/2026-12-01-ai-interoperability-design.md`, phase 2.

**Delivery status:** Completed. The checklist below preserves the original
test-first implementation sequence, not outstanding work. Verification covers
the shared authoring library, its editor adapters and the packaged standalone
CLI. Transport and live-bridge integrations are separate.

## Global Constraints

- Never commit or push automatically. Work in `.worktrees/feature-ai-interop-format`; preserve existing changes.
- Preserve `animatorfx-model` and `animatorfx-player` runtime dependency and Java 21 guarantees.
- Preserve the signatures and behavior of public editor `Command` and `Commands` APIs; editor commands and CLI edits share the extracted implementation.
- Reuse the production reader and writer, preserve assets, and warn that unknown native members can be lost when rewriting.
- Initial typed edit operations are layer rename and numeric/vector property edits, including inserting or updating a keyframe; full authoring coverage is a phase 3 requirement.
- Live editor mutations and MCP are outside this phase. The automation API is transport-independent.
- Video-containing documents are rejected by frame rendering with an explicit unsupported error.
- User approval is required for CLI writes: dry-run by default; `--yes` explicitly authorizes a write. No implicit overwrite of a different output file.
- Execute from the worktree root with JDK 27, e.g. `export JAVA_HOME=$(/usr/libexec/java_home -v 27)`.

## Files and ownership

- `pom.xml`: reactor and dependency management for `animatorfx-automation`.
- `animatorfx-automation/pom.xml`, `src/main/java/module-info.java`: dependencies, JPMS and CLI distribution.
- `animatorfx-automation/src/main/java/com/dlsc/animatorfx/automation/LayerEdits.java`: extracted, pure layer edit operations.
- `.../DocumentSnapshot.java`, `DocumentEdits.java`, `AutomationException.java`: file snapshot/revision, typed edit batch, validation and categorized errors.
- `.../FrameRenderer.java`: bounded JavaFX snapshots and PNG encoding, independent of the UI.
- `.../cli/AnimatorCli.java`, `.../cli/Main.java`: argument handling and process entry point.
- `animatorfx-automation/src/assembly/` and `src/main/scripts/`: per-platform archive and launchers.
- `animatorfx-editor/pom.xml`, `src/main/java/module-info.java`, `doc/Commands.java`: dependency and behavior-preserving adapters.
- `animatorfx-automation/src/test/java/...`: focused tests for the shared code, CLI and rendering.
- `README.md`, `AGENTS.md`, `docs/format/README.md`: installation, command examples and module map.

## Contracts

`LayerEdits` supplies `static Animation updateLayer(Animation before, String id, UnaryOperator<Layer> edit)`, `static Animation setProperty(Animation before, String id, String key, Animatable<?> value)`, and `static Animation setValueAt(Animation before, String id, String key, double time, Object value, boolean autoKey)`. These preserve current editor normalization, no-op identity, keyframe ID/easing and time-clamping semantics. Editor commands retain their existing names and delegate to these methods.

`DocumentSnapshot` is an immutable value containing the normalized absolute source path, SHA-256 digest of the bytes read and its `AnimationFile`. `static DocumentSnapshot read(Path path)` reads bytes once, computes the digest over those bytes, then parses those same bytes. It rejects missing/unreadable/invalid files without changing them. `DocumentEdits.apply(DocumentSnapshot base, List<Edit> edits)` returns a candidate and a change summary; it never mutates the snapshot or writes a file. `Edit` is a sealed interface with `RenameLayer(String id, String name)` and `SetValue(String id, String property, double time, Object value, boolean autoKey)`. Set values initially support JSON numbers and two-number vectors; reject unsupported types and unknown targets instead of silently ignoring them.

An edit batch validates every operation against the evolving candidate; a missing, locked or locked-ancestor target rejects the whole batch. A candidate is serialized and read back through the native reader before it is eligible to save. Asset bytes remain unchanged. The save operation compares the current source digest with the base digest immediately before writing, rejects a mismatch, and uses `AnimationIO.write` for atomic replacement. A non-cooperating external writer can race between the check and replace; document this limitation. Do not write to a different existing path.

CLI grammar:

```text
animatorfx inspect FILE [--document]
animatorfx validate FILE
animatorfx render FILE --time SECONDS --output FILE.png [--max-size PIXELS]
animatorfx edit FILE --operations FILE.json [--yes]
```

`inspect` returns a JSON summary and `--document` returns the complete native document JSON without asset bytes. `validate` returns JSON with `valid:true` or a categorized diagnostic including the native JSON path. `render` writes one PNG per invocation, never overwriting an existing file, with max-size default 512 and accepted range 1–2048. `edit` reads a JSON array, for example:

```json
[
  {"kind":"renameLayer","id":"dot","name":"Indicator"},
  {"kind":"setValue","id":"dot","property":"transform.position","time":0.5,"value":[60,40],"autoKey":true}
]
```

Without `--yes`, `edit` reports the proposed changes and does not write. With `--yes`, it warns that unknown fields may be discarded, checks the revision, and replaces the source. Stdout contains a JSON result; stderr carries diagnostics and warnings. Exit codes: `0` success/dry-run, `2` arguments, `3` invalid input/document, `4` unsupported rendering/operation, `5` conflict, `6` I/O or toolkit failure. Diagnostics do not include asset bytes or secrets.

---

### Task 1: Shared edit extraction

**Files:** Create `animatorfx-automation/pom.xml`, `src/main/java/module-info.java`, `src/main/java/com/dlsc/animatorfx/automation/LayerEdits.java`, `src/test/java/com/dlsc/animatorfx/automation/LayerEditsTest.java`. Modify root `pom.xml`, editor POM, editor `module-info.java`, and editor `doc/Commands.java`.

**Interfaces:** Produces the three `LayerEdits` methods above. `Commands.updateLayer`, `setProperty`, and `setValueAt` keep their existing signatures.

- [ ] Add the new Maven module, managed version, model dependency and JUnit test dependency. Its module exports `com.dlsc.animatorfx.automation`; add it as an editor dependency and `requires` in the editor module descriptor.
- [ ] Write `LayerEditsTest` to require an equal replacement to return the same document instance, update a nested layer by ID, and preserve the ID/easing of a keyframe updated at the same time. A representative assertion is:

```java
Animation before = Animation.create("test", 100, 100, 2);
assertSame(before, LayerEdits.updateLayer(before, "missing", layer -> layer));
```

- [ ] Run `./mvnw -pl animatorfx-automation -am -Dtest=LayerEditsTest -Dsurefire.failIfNoSpecifiedTests=false test` and confirm failure because `LayerEdits` is absent.
- [ ] Extract the existing `Commands.editLayer`, audio/video normalization, value-at-time and their necessary helpers into `LayerEdits`, preserving their behavior. Change `Commands` to delegate rather than maintaining a second implementation. Do not introduce locked-layer checks into this primitive: existing UI callers already decide which layers may be edited, and the automation batch adds that check separately.
- [ ] Run the new tests and `./mvnw -pl animatorfx-editor -am -Dtest=CommandsTest,EditorDocumentTest -Dsurefire.failIfNoSpecifiedTests=false test`; all must pass. Test animated audio/video normalization and unchanged identity through existing editor tests.

### Task 2: Snapshots and atomic edit batches

**Files:** Create `DocumentSnapshot.java`, `DocumentEdits.java`, `AutomationException.java`, and `DocumentEditsTest.java` under the automation module.

**Interfaces:** Consume `LayerEdits`; produce the snapshot, typed operations and result specified above. `AutomationException` carries the stable categories `INVALID_INPUT`, `INVALID_DOCUMENT`, `UNSUPPORTED`, `CONFLICT`, and `IO`, plus an optional native JSON path.

- [ ] Write tests using a temporary `.afx` containing an unlocked layer and a nested locked group. Check rename, static and keyframed numeric/vector values, retained asset bytes, missing IDs, unsupported types, locked ancestors, and that a rejected second edit leaves the input untouched. Check that a changed file produces `CONFLICT` and is not overwritten.
- [ ] Run the focused test and confirm it fails because the snapshot and edit classes do not exist.
- [ ] Implement reading and hashing of the same file bytes; define the two typed edit records and an immutable batch result. Check layer existence and all ancestor locks before each edit, convert JSON scalars/vectors to the corresponding model value type, validate finite times and values, call `LayerEdits`, and round-trip the candidate with `AnimationIO` before returning it.
- [ ] Implement source-only save using the source revision check and `AnimationIO.write`. Preserve all asset bytes. Return a warning on every rewrite explaining that unknown native JSON fields may be lost; do not claim the revision check protects against non-cooperating concurrent writers.
- [ ] Run `./mvnw -pl animatorfx-automation -am -Dtest=DocumentEditsTest -Dsurefire.failIfNoSpecifiedTests=false test`.

### Task 3: CLI inspection, validation and edits

**Files:** Create `cli/AnimatorCli.java`, `cli/Main.java` and `cli/AnimatorCliTest.java`; update `module-info.java`.

**Interfaces:** `AnimatorCli.run(String[] args, PrintStream out, PrintStream err)` returns the process exit code. `Main.main` calls it and exits with that code. CLI grammar and result/error rules are defined above.

- [ ] Write tests invoking `AnimatorCli.run` with temporary files and captured streams. Cover inspect summary, `--document`, valid and malformed input with native path, malformed arguments, edit dry-run, explicit `--yes`, failed edits and conflict behavior. Verify original bytes are unchanged for dry-run or error.
- [ ] Run the focused test and confirm failure because the CLI classes are absent.
- [ ] Implement argument parsing with exact options shown above; parse operations using the model JSON parser and require the expected field types and kinds. Emit JSON via `JsonWriter`. Map errors to the documented exit codes; write warnings and diagnostics to stderr. Do not initialize JavaFX for inspect, validate or edit.
- [ ] Run `./mvnw -pl animatorfx-automation -am -Dtest=AnimatorCliTest -Dsurefire.failIfNoSpecifiedTests=false test`.

### Task 4: Standalone frame rendering

**Files:** Create `FrameRenderer.java`, `FrameRendererTest.java`; update CLI and automation POM.

**Interfaces:** `FrameRenderer.render(AnimationFile file, double time, int maxSize)` returns PNG bytes or throws a categorized exception. Dimensions are scaled to fit within `maxSize` without enlarging; time must be finite and in `0..duration`.

- [ ] Write headless tests rendering the pulse at two distinct times; decode the PNGs and check their bounded dimensions and different pixels. Test nonfinite/out-of-range time, `maxSize` outside 1–2048, a video layer, and a pre-existing output file. The last three must not create or overwrite an output.
- [ ] Run the focused test and confirm failure because `FrameRenderer` is absent.
- [ ] Implement rendering with the existing `Evaluator`, `Renderer`, snapshot parameters and PNG encoding as used by `AiPreviewFrames`. Run all scene graph work on the JavaFX application thread, dispose the renderer, reject video before rendering and report unavailable toolkit/fonts/media rather than returning misleading content. Initialize JavaFX only when rendering; terminate standalone CLI cleanly after rendering.
- [ ] Implement `render` using a newly created output file; on a failed write remove only the file created by this invocation. Run `./mvnw -pl animatorfx-automation -am -Dtest=FrameRendererTest,AnimatorCliTest -Dsurefire.failIfNoSpecifiedTests=false test` with the parent's Monocle settings.

### Task 5: Distribution and user documentation

**Files:** Create `src/main/scripts/animatorfx`, `src/main/scripts/animatorfx.cmd`, `src/assembly/cli.xml`; update automation POM, `README.md`, `AGENTS.md` and `docs/format/README.md`.

**Interfaces:** Build a platform-specific archive containing `lib/` and both launchers. Launchers run `com.dlsc.animatorfx.automation.cli.Main` with the distribution's libraries and an installed JDK 27, forwarding arguments without shell evaluation.

- [ ] Add an integration test that starts the actual launcher from the assembled archive against a temporary copy of `pulse.json`, validates the JSON result and exit code, and checks that no editor window is required. Test arguments containing spaces.
- [ ] Run the integration test before assembly/launchers exist and confirm it fails for that reason.
- [ ] Configure Maven dependency copying and assembly so the archive includes the module and its runtime dependencies for the build platform. Supply POSIX and Windows launchers; add no editor or AI-provider libraries. Document platform-specific builds and the JDK requirement.
- [ ] Document all four commands with real invocations, operation JSON, exit codes, revision and unknown-field warnings, no-overwrite behavior, headless/JavaFX requirements, video limitation, and the file-race limitation. Add the automation module to the module map.
- [ ] Run the launcher integration test and `./mvnw -pl animatorfx-automation -am test`; run the existing sample `ReadmeTest` after editing README.

### Task 6: Phase acceptance

- [ ] Run `./mvnw -pl animatorfx-editor -am test` and the automation distribution integration test. Inspect test reports for failures and skips; no provider calls are made.
- [ ] Exercise inspect, validate, dry-run edit, approved edit and PNG rendering from the assembled launcher on a temporary sample. Verify the source is unchanged before approval and altered only after approval.
- [ ] Review module dependencies, public editor API compatibility, unrelated working-tree changes and `git diff --check`. Do not commit.
- [ ] Update the MCP capability inventory and write its detailed plan against the actual automation interfaces before beginning phase 3.
