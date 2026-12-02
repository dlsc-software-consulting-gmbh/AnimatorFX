# AnimatorFX contributor guidance

See the [README](README.md) for requirements, development commands and the module map, and the
[user manual](docs/USER_MANUAL.md) for application behavior.

- `animatorfx-model`: immutable document model, interpolation and `.afx` I/O; no JavaFX.
- `animatorfx-player`: evaluation, rendering and playback.
- `animatorfx-automation`: shared edits, snapshots and standalone CLI; no editor dependency.
- `animatorfx-import`: SVG, Lottie and FXML import and Lottie export.
- `animatorfx-editor`: authoring UI, document commands and AI integration.
- `animatorfx-samples`: runtime-only demos and sample animations.

Use JDK 27 as `JAVA_HOME` for the whole build. Model and player target Java 21 and must not
acquire third-party compile/runtime dependencies. Use the Maven wrapper:

```bash
./mvnw clean install
./mvnw -pl animatorfx-model test
./mvnw -pl animatorfx-editor -Dtest=MainWindowTest test
```

Tests needing JavaFX use the project's headless Monocle configuration. Editor tests must use
temporary session directories. Editor changes replace immutable documents through commands so
undo and asset handling remain consistent. JavaFX property accessors, getters and setters are
`final`; document the property on its `xxxProperty()` method, not its getter or setter.

See the [native format reference](docs/format/README.md) for `.afx` structure and validation.
See the [automation CLI](README.md#automation-cli) for standalone commands.
Shared automation uses native values, not the editor AI fragment schema.
Normal tests must not invoke `AiQualityEvaluation` main or make AI provider calls.
