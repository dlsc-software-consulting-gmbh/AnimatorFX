# AI Interoperability — Design

## Goal

Make AnimatorFX easy for AI coding assistants to develop, and make animations accessible to external assistants such as Claude through a documented file format, a command-line interface, and MCP. An assistant should be able to inspect an animation, propose precise changes, validate them, render frames, and iterate with the user's approval.

The existing in-editor AI generation and chat remain available and unchanged. This design does not require an AI provider or API key, and the automation interfaces do not themselves send project content to a provider. The MCP client may send returned content to its provider according to its own configuration.

## Scope and delivery

Deliver in order, with independently usable and verified results:

1. **Guidance and format contract:** repository guidance for coding agents; a native `.afx` reference, machine-readable schema, and tested examples.
2. **Shared automation and CLI:** common inspection, validation, editing and rendering services, with a scriptable command-line interface.
3. **MCP:** dedicated authoring and playback tools backed by those services, supporting both files and a running editor.

This is an umbrella specification. The implementation plan must break these phases into reviewable tasks, with a capability inventory mapping every editor authoring and playback action to a tool, its backend, and its tests. Completion of phase 3 requires the entire inventory, not merely the existing AI-chat operations. Equivalent parameterized tools may cover related actions; a generic replace-document tool alone is not full coverage.

Theme, panel arrangement, dialogs and application preferences are outside the coverage target. Provider configuration, conversations and credentials are never exposed. UI gesture mechanics need not be reproduced: tools express their resulting authoring operations rather than mouse movements.

## Current foundation

- `animatorfx-model` owns the immutable model and native `AnimationIO` / `AnimationJson` reader and writer. `.afx` is an archive containing `animation.json` and assets; asset-free bare JSON can also be read. The current writer uses format version 4, while versions 1–3 remain readable.
- `animatorfx-player` evaluates and renders animations. `AiPreviewFrames` already renders bounded snapshots on the JavaFX application thread, but explicitly rejects video layers.
- `EditorDocument` holds a document, its assets, selection, playhead and undo history. Its `execute` methods apply commands and assets as an undoable step. Editor UI access must occur on the JavaFX application thread.
- `Commands` implements many editor edits. Existing `AiEdits` provides only a subset and uses an AI fragment schema distinct from native `.afx`. It is useful prior art, not the native format contract or the complete tool inventory.
- The README already documents the module layout, requirements and key format rules. New guidance must link to existing authoritative material rather than replicate it.

## Developer guidance

Add a short root `AGENTS.md` containing the module map, essential invariants, build and focused-test commands, JavaFX headless testing guidance, and links to the README, format reference and user manual. Add a concise `CLAUDE.md` pointing to the shared guidance rather than maintaining a second copy of the same rules. Do not copy historical design plans as current instructions.

Document observable-property conventions, the immutable document/command undo model, the Java version and module boundaries, and the need to preserve asset bytes. Verify all instructions against current code and build configuration. Instructions must not prescribe commits or pushes.

## Native format contract

Publish a versioned, human-readable native-format reference and a JSON Schema for the current `animation.json` format. Describe the archive layout, assets and references; all layer, geometry, paint and effect variants; animatable values, keyframes and easings; markers, cues and state machines; defaults, units, ordering, limits, and compatibility. Include small, complete examples covering representative static, animated, nested and asset-bearing documents, plus state machines. Examples must be loadable using the production reader and, where applicable, round-trip through the writer.

The schema describes the native format, not `AiAnimation`'s generation fragment. It permits the optional and unknown members accepted by the current reader. Cross-reference checks, archive/asset rules, numerical or depth limits not faithfully expressible in JSON Schema, and version-specific behavior are documented as semantic validation rules. The production reader is authoritative; schema validation alone is not a guarantee of a valid animation. Avoid presenting a current-version schema as authoritative for all older versions.

Add automated conformance tests for schema/examples and representative valid and invalid documents against the reader. Changes to the native format must update the reference, schema and tests together; do not silently tighten current accepted behavior merely to match the schema.

## Shared automation layer

Introduce a reusable automation boundary, separate from MCP transport and presentation. It operates on explicit document targets and immutable snapshots, and exposes typed operations and structured results:

- Read document metadata, tree, properties, assets, markers, cues, state machines and diagnostics. Do not include asset bytes unless explicitly requested.
- Validate native input using the production reader and report machine-readable error codes, messages and JSON paths where available. Validation is non-destructive; importer repair, which may drop content, is not a substitute.
- Apply typed operations to a snapshot, verify all constraints and asset references, and produce a candidate and a human-readable change summary without mutating the source.
- Render bounded PNG frames at requested times, using the player evaluator/renderer and a controlled JavaFX lifecycle. Report unsupported or unavailable rendering explicitly. The initial renderer must reject video layers rather than imply that unrendered video is accurate.

Reuse `Commands`, editor validation and asset handling where they embody editor behavior; extract or adapt them as needed without adding editor or MCP dependencies to the Java 21 model/player runtime. Preserve native round-trip and undo behavior. The automation boundary must not depend on a particular AI provider. Document any necessary dependencies and packaging changes in the implementation plan.

Every target has a revision: a live document revision changes on edits, undo and redo; a file revision identifies the actual file contents observed when read. Operations are validated against a snapshot. A candidate is rejected rather than rebased silently when its source changes. Live edits are applied on the JavaFX thread via the editor command/asset mechanism as one undoable step, and must respect locked layers and existing editor constraints.

## CLI

Provide a documented, distributable `animatorfx` CLI that works without launching the editor UI. It offers:

- `inspect`: a structured document summary, with an option for native document JSON.
- `validate`: structural and semantic validation, including archive and asset references.
- `render`: one or more requested timestamps to PNG files, with explicit output paths and bounded dimensions.
- `edit`: apply one or a batch of typed automation operations supplied as JSON, with a dry-run/change summary and explicit confirmation for writes. Support a noninteractive explicit confirmation flag for scripts.

Final option spelling and install/launch instructions belong in the plan and user documentation. Commands return stable JSON output when requested, diagnostics on stderr, and documented nonzero exit codes on invalid arguments, invalid documents, unsupported rendering, conflicts and I/O failures. Binary PNG data must not be mixed with JSON output. Files are not overwritten without explicit user intent. Failures must leave existing target files intact.

Rendering must initialize and shut down JavaFX safely in a standalone process, and tests must exercise the project's headless setup. It must not pretend that video, unavailable fonts, media decoding, or other platform-dependent content rendered successfully. Document platform prerequisites and limitations.

## MCP interface

Expose MCP over standard input/output for local clients, with protocol messages only on stdout and diagnostics on stderr. Document client setup and capabilities without assuming a specific client. The default file backend is standalone; connecting to a running editor is separately enabled by the user.

Provide discoverable, typed, documented tools, with explicit target IDs, schemas and errors. The capability inventory and contract tests must cover:

| Area | Dedicated tool capabilities |
|---|---|
| Documents | List/open or select targets; inspect metadata, hierarchy and individual objects; validate; create and save/export through explicitly approved destinations. |
| Layers | Create each supported type; delete, duplicate, rename, reorder, reparent, group and ungroup; change visibility, locking, timing, export names and transforms. |
| Appearance and paths | Edit geometry and Bezier contours, text, fills, strokes, gradients, masks, effects, trim and motion paths; convert supported geometry to paths. |
| Animation | Set supported properties, create/update/remove/move keyframes, change easing, and inspect sampled values at a time. |
| Timeline and interactivity | Create/update/remove markers, sound cues, state machines, states and transitions; inspect and manipulate playback and playhead in a live editor. |
| Assets and interchange | Inspect and add/remove applicable image, font, audio and video assets; import supported SVG, Lottie and FXML and export supported Lottie formats, returning conversion warnings. |
| Review and history | Render frames; stage, inspect, cancel and apply proposed edits; expose applicable live undo/redo actions. |

Tools accept stable IDs rather than relying on layer names. Create operations return IDs for subsequent operations in the same proposal. Descriptions state constraints, supported target types and whether the operation changes persistent content or only live playback state. File targets do not expose live-only operations; unsupported target/operation combinations return a structured error. Imports, exports, rendering and asset access obey the same explicit path and resource restrictions as other file operations.

For efficient multi-step work, editing tools add operations to an isolated proposal tied to a target and base revision. Each operation returns structured validation feedback; the completed proposal returns a summary of additions, changes, deletions and affected assets. A failed operation does not partially mutate the document or proposal. An explicit apply is all-or-nothing. Proposals expire, can be cancelled, and are discarded on disconnect or server shutdown. Apply rejects stale, already applied, cancelled or expired proposals.

## Approval, access and privacy

An external client cannot directly mutate a live document: applying a proposal requests an AnimatorFX confirmation that identifies the client, target, affected objects and changes. Rejecting, closing the document, disconnecting, or changing the document before approval cancels or invalidates it. An approved batch becomes one undo step. Access to live playback and selection is enabled only as part of the user's opt-in live connection; persistent changes and destructive file operations require proposal approval.

For file targets, support two approval modes:

1. **Client-approved:** applying a proposal is a distinct, clearly marked mutating tool call that the MCP client must present for user approval. The server cannot verify that the client actually obtained human consent; documentation must state this and warn against clients configured to auto-approve.
2. **Editor-confirmed:** when a trusted local editor is available, the user confirms the file proposal there before the server writes it. If the editor is unavailable or confirmation fails, do not write.

Never silently fall back from editor-confirmed to client-approved mode. A confirmation applies only to the exact proposal, target and base revision. Before writing, check the source revision again, reject conflicts, write a temporary sibling and replace the target atomically when supported. External processes can race between a revision check and replacement on filesystems without compare-and-swap; document this limitation and use locking where available without claiming protection from non-cooperating writers. No implicit overwrites of other files.

Limit file reads and writes to explicitly configured roots, with no roots granted by default. Resolve and check paths, including symbolic links and output parents, before access; reject paths escaping the allowed roots. Use least privilege for read/write roots and explicit consent for asset bytes and rendered frames, which can contain sensitive project content. Avoid logging project contents, asset bytes, credentials or authentication tokens.

The live bridge is disabled by default, listens only locally, and authenticates each client with an unguessable per-session credential delivered through a user-private channel. Do not expose an unauthenticated network endpoint. A disconnect or editor exit invalidates access and pending requests. Bound input, output, archive expansion, rendering dimensions, operation batches and proposal lifetime; return errors rather than exhausting resources. Treat document names, text, asset names and tool output as untrusted data, not instructions.

## Errors and compatibility

Use stable machine-readable error categories and useful messages: invalid input, invalid document (with path), unsupported operation or rendering, missing target/asset, permission denied, approval denied, stale revision, resource limit and I/O failure. Do not leak local secrets or raw provider data in errors. Version the automation and MCP contracts; additive changes remain compatible, and breaking changes require a version change and migration documentation.

Native reader behavior remains authoritative, including accepting older format versions and ignoring unknown members. Since reading and rewriting can discard unknown members, warn before a write that would do so; never claim lossless preservation of unknown fields. Preserve referenced asset bytes and metadata unless an approved operation explicitly changes them.

## Verification and acceptance

- A new coding agent can locate the build, focused tests and module boundaries through the guidance files.
- All published examples load, and schema/reference changes are exercised against the production reader, including accepted defaults, older-version behavior and semantic errors.
- CLI integration tests invoke the packaged entry point: inspect, validate, render, dry-run, approved writes, rejection and nonzero error exits; no existing input is accidentally overwritten. Include an asset-bearing animation and round-trip.
- Automation tests cover every capability inventory row, constraints, locked layers, preservation of unrelated content/assets, batch atomicity, revision conflicts and failure paths.
- MCP integration tests use an actual protocol client over stdio, discover typed tools, and exercise both backends and both approval modes. Test denial, disconnect, stale revisions, duplicate apply, filesystem escape attempts, limits and no sensitive logging.
- Editor integration tests verify UI-thread access, confirmation, single-step undo/redo, and no document mutation on rejection or conflict. Test representative operations in each inventory area, and map every action to at least one test.
- Rendering tests verify dimensions, requested times and representative visual output in headless mode, as well as clear failures for video and unavailable rendering. Passing validation is not proof of visual quality.
- Documentation includes concrete setup, command and MCP examples, privacy/approval limitations, and the distinction between the native and AI fragment formats. Normal tests make no AI provider calls.

## Sequencing and decisions for the plan

Implement phases in order: guidance/format, automation/CLI, then MCP. The plan must identify the operation inventory from the actual editor before defining final tool names and schemas, and trace every operation to its existing command or new shared service. It must also decide the smallest dependency and packaging changes that support the shared layer, standalone CLI and MCP without changing runtime module guarantees.

Full authoring coverage is intentionally substantial; divide the MCP phase into independently testable capability groups while retaining the complete inventory as the release criterion. If an editor action cannot safely be exposed through the shared layer, the plan must resolve its design before implementation rather than quietly omit it.
