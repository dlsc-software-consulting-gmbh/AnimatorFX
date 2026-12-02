# AI Interoperability: Guidance and Format Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give coding agents concise repository guidance and give animation authors a tested native `.afx` reference and JSON Schema.

**Architecture:** Documentation and a Draft 2020-12 schema describe the existing format; the existing reader remains the authority for semantic validation. JUnit conformance tests exercise the published artifacts using a test-only schema validator, without changing production model dependencies or file behavior.

**Tech Stack:** Java 21 model, JUnit Jupiter, Maven, JSON Schema Draft 2020-12, test-scope `com.networknt:json-schema-validator:1.5.6`.

**Spec:** `docs/superpowers/specs/2026-12-01-ai-interoperability-design.md` (phase 1). CLI and MCP will each receive a detailed plan after the preceding phase, as agreed.

## Global Constraints

- Never commit or push automatically; leave all work in the working tree.
- Preserve unrelated working-tree changes; inspect each file immediately before editing.
- The model and player have no third-party compile/runtime dependencies. The schema validator is test scope only.
- Current native format is version 4; versions 1–3 remain readable. The AI generation fragment is a different format.
- Unknown members are ignored by the native reader; optional fields take defaults. Do not change reader behavior to make tests pass.
- Use JDK 27 for the Maven reactor; model and player compile with `--release 21`. Confirm `JAVA_HOME`, not just `java` on `PATH`.
- Native-reader semantic validation remains authoritative; schema validation cannot establish archive or reference integrity.
- Documentation and examples must describe the implementation, not stale historical plans.

## Files and ownership

- `AGENTS.md`: concise shared coding-agent instructions.
- `CLAUDE.md`: pointer to `AGENTS.md`; no duplicated rules.
- `docs/format/README.md`: native format reference and compatibility/validation caveats.
- `docs/format/animation-v4.schema.json`: structural schema for current native `animation.json`.
- `docs/format/examples/pulse.json`, `group.json`, `state-machine.json`: small, asset-free, native JSON examples.
- `animatorfx-model/pom.xml`: test-only schema validator dependency.
- `animatorfx-model/src/test/java/com/dlsc/animatorfx/model/io/FormatContractTest.java`: schema, reader and example conformance.
- `README.md`: link to the new reference; correct the wrapper version if still inaccurate when edited.

All commands below run from the repository root. Set `JAVA_HOME` to an installed JDK 27, for example on this machine `export JAVA_HOME=$(/usr/libexec/java_home -v 27)`. The command does not change the user's persistent shell configuration.

---

### Task 1: Shared agent guidance

**Files:** Create `AGENTS.md`, `CLAUDE.md`. Modify `README.md`.

**Interfaces:** No code interface. Both instruction files must be readable from the repository root; the Claude file points to the shared file.

- [ ] Inspect `README.md` modules/development sections, `pom.xml`, `.mvn/wrapper/maven-wrapper.properties`, `animatorfx-editor/src/main/java/com/dlsc/animatorfx/editor/doc/EditorDocument.java` and representative JavaFX properties immediately before drafting.
- [ ] Write `AGENTS.md` with the five module responsibilities; JDK 27 build and focused Maven test commands; model/player Java 21 dependency boundary; immutable model and command-based undo; headless JavaFX testing; final JavaFX property methods and Javadocs on the property accessor. Link to `README.md`, `docs/USER_MANUAL.md` and the format reference from Task 3. Do not prescribe git commits.
- [ ] Write `CLAUDE.md` as a short instruction to read `AGENTS.md`; do not maintain a second copy of the guidance.
- [ ] Link the new reference from README's format section. If the wrapper version still disagrees with `.mvn/wrapper/maven-wrapper.properties`, correct that specific claim; do not overwrite concurrent README changes.
- [ ] Check the commands against the current POM and wrapper configuration. No documentation-only test is required; the reference link will resolve after Task 3.

### Task 2: Structural schema and conformance

**Files:** Modify `animatorfx-model/pom.xml`. Create `docs/format/animation-v4.schema.json` and `animatorfx-model/src/test/java/com/dlsc/animatorfx/model/io/FormatContractTest.java`.

**Interfaces:** The schema validates `animation.json` trees, not `.afx` zip bytes. `FormatContractTest` loads it from `../docs/format/animation-v4.schema.json` relative to the model module. This test dependency must remain `test` scope.

- [ ] Add the following dependency to the model POM:

```xml
<dependency>
    <groupId>com.networknt</groupId>
    <artifactId>json-schema-validator</artifactId>
    <version>1.5.6</version>
    <scope>test</scope>
</dependency>
```

- [ ] Create the following initial test class. Its first test fails until the schema exists; the writer fixture checks realistic nested and animated output rather than a hand-written schema constant.

```java
package com.dlsc.animatorfx.model.io;

import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion.VersionFlag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class FormatContractTest {
    private static JsonSchema schema() throws Exception {
        String text = Files.readString(Path.of("..", "docs", "format", "animation-v4.schema.json"));
        return JsonSchemaFactory.getInstance(VersionFlag.V202012).getSchema(text);
    }

    @Test
    void acceptsMinimalDocumentAndWriterOutput() throws Exception {
        JsonSchema schema = schema();
        String minimal = "{\"formatVersion\":4,\"width\":100,\"height\":100,\"duration\":2}";
        assertTrue(schema.validate(minimal, com.networknt.schema.InputFormat.JSON).isEmpty());
        String kitchenSink = JsonWriter.write(AnimationJson.toJson(KitchenSink.animation()));
        assertTrue(schema.validate(kitchenSink, com.networknt.schema.InputFormat.JSON).isEmpty());
        assertDoesNotThrow(() -> AnimationJson.fromJson(Json.parse(minimal)));
    }

    @Test
    void rejectsWrongStructuralTypesButAllowsUnknownMembers() throws Exception {
        JsonSchema schema = schema();
        String invalid = "{\"formatVersion\":4,\"width\":\"wide\",\"height\":100,\"duration\":2}";
        String extensible = "{\"formatVersion\":4,\"width\":100,\"height\":100,\"duration\":2,\"future\":true}";
        assertFalse(schema.validate(invalid, com.networknt.schema.InputFormat.JSON).isEmpty());
        assertTrue(schema.validate(extensible, com.networknt.schema.InputFormat.JSON).isEmpty());
        assertThrows(AnimationFormatException.class, () -> AnimationJson.fromJson(Json.parse(invalid)));
        assertDoesNotThrow(() -> AnimationJson.fromJson(Json.parse(extensible)));
    }
}
```

- [ ] Run `JAVA_HOME=$(/usr/libexec/java_home -v 27) ./mvnw -pl animatorfx-model -Dtest=FormatContractTest test`. Expect failure because the schema file does not exist. Dependency resolution is expected because the manifest changed.
- [ ] Implement the Draft 2020-12 schema from `AnimationJsonReader`, `AnimationJsonWriter`, `Defaults`, model constructors and existing format tests. Start with this root:

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "title": "AnimatorFX animation.json, format version 4",
  "type": "object",
  "required": ["formatVersion", "width", "height", "duration"],
  "properties": {
    "formatVersion": { "const": 4 },
    "name": { "type": "string" },
    "width": { "type": "number" },
    "height": { "type": "number" },
    "frameRate": { "type": "number" },
    "duration": { "type": "number" },
    "background": { "$ref": "#/$defs/color" },
    "layers": { "type": "array", "items": { "$ref": "#/$defs/layer" } }
  },
  "$defs": {
    "color": { "type": "string", "pattern": "^#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?$" }
  }
}
```

  Extend this root with the reader's `markers`, `assets`, `cues` and `stateMachines`. Define reusable schemas for vectors, easings, typed animatable values and keyframes; transforms; paths and contour vertices; paints/stops; strokes, trim, masks, effects and motion paths; and all seven layer types. Required fields and enum spellings must match the reader. Include recursion for group children. Constrain array lengths and primitive types the reader checks. Leave unknown members permitted, including on nested objects. Verify numeric boundaries against constructors instead of assuming the root fragment above is sufficient.
- [ ] Add cases to `FormatContractTest` covering valid and invalid geometry, vector lengths, keyframes, easing, layer variants, nested groups, audio/video, state machines, and the reader's accepted optional/default fields. Include zero-valued root dimensions and duration: the current reader does not impose positivity there. Add a case where schema passes but the reader rejects a missing asset reference, demonstrating the semantic boundary.
- [ ] Run the targeted command again and then `JAVA_HOME=$(/usr/libexec/java_home -v 27) ./mvnw -pl animatorfx-model test`. Expect all tests to pass and the enforcer to accept the test-only dependency.

### Task 3: Reference and executable examples

**Files:** Create `docs/format/README.md`, `docs/format/examples/pulse.json`, `docs/format/examples/group.json`, `docs/format/examples/state-machine.json`. Modify `FormatContractTest.java`.

**Interfaces:** Every JSON example is a complete, asset-free native document accepted by `AnimationIO.read(Path)` and the version-4 schema. The reference links to an existing asset-bearing sample archive instead of publishing asset metadata without bytes.

- [ ] Add this test method to `FormatContractTest` before creating the examples:

```java
@Test
void publishedExamplesLoadValidateAndRoundTrip() throws Exception {
    JsonSchema schema = schema();
    Path examples = Path.of("..", "docs", "format", "examples");
    for (String name : new String[] {"pulse.json", "group.json", "state-machine.json"}) {
        Path path = examples.resolve(name);
        String text = Files.readString(path);
        assertTrue(schema.validate(text, com.networknt.schema.InputFormat.JSON).isEmpty(), name);
        var file = AnimationIO.read(path);
        var bytes = new java.io.ByteArrayOutputStream();
        AnimationIO.write(file, bytes);
        var restored = AnimationIO.read(new java.io.ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(file.animation(), restored.animation(), name);
    }
}
```

- [ ] Run `JAVA_HOME=$(/usr/libexec/java_home -v 27) ./mvnw -pl animatorfx-model -Dtest=FormatContractTest test`. Expect failure because example files do not exist.
- [ ] Create `pulse.json` from the complete native pulse example in README, including stable IDs for the layer and keyframes. Create `group.json` with a group containing two named shape layers, and `state-machine.json` with two markers, two states and an event transition. Assign stable IDs to every layer/keyframe to make round-trip comparisons deterministic. Validate the state machine against `StateMachine` constructors and `AnimationJsonReader`, not the AI fragment format.
- [ ] Write the reference from the actual reader, writer and model types. Cover archive layout, assets and byte preservation; all layer/geometry/paint/effect variants and their required and optional members; path vertices and tangent semantics; keyframes/easing; defaults; markers, cues and state-machine rules; units and layer ordering; version migration, unknown fields and semantic validation. Link all three examples, the schema, and an existing asset-bearing archive in `animatorfx-samples/animations` after confirming it actually contains an asset. Explain that bare JSON cannot carry referenced assets. Include a reader API example using `AnimationIO.read(Path)`.
- [ ] Add tests loading the selected asset-bearing `.afx` through `AnimationIO`, checking its assets are present, writing it to a byte array and reading it back. Compare document content and asset bytes by ID; validate its native JSON via `AnimationJson.toJson`.
- [ ] Add tests showing versions 1, 2 and 3 still load with `AnimationJson.fromJson`, and that a document with an invalid semantic reference is rejected even when structurally accepted by the v4 schema. Do not require old-version documents to pass the v4 schema.
- [ ] Run `JAVA_HOME=$(/usr/libexec/java_home -v 27) ./mvnw -pl animatorfx-model -Dtest=FormatContractTest test`. Expect all tests to pass.

### Task 4: Phase acceptance

**Files:** Review `AGENTS.md`, `CLAUDE.md`, `README.md`, `docs/format/`, `animatorfx-model/pom.xml` and `FormatContractTest.java`.

**Interfaces:** Phase 2 consumes the published format reference, schema and production reader; no CLI or MCP API is introduced here.

- [ ] Cross-check every reference section against `AnimationJsonReader`, `AnimationJsonWriter`, `Defaults` and the relevant model constructors. In particular, check nullable versus missing values, generated IDs, ordering, historical versions and audio/video asset requirements.
- [ ] Run `JAVA_HOME=$(/usr/libexec/java_home -v 27) ./mvnw -pl animatorfx-model test` and verify the test summary includes `FormatContractTest` with no failures or errors.
- [ ] Run `git diff --check` and inspect the new untracked files as well as tracked diffs. Confirm only the intended changes were made and preserve concurrent work.
- [ ] Report the finished first phase without committing. Before implementing phase 2, write its detailed plan against the completed format and existing command/renderer APIs; repeat for MCP after phase 2.
