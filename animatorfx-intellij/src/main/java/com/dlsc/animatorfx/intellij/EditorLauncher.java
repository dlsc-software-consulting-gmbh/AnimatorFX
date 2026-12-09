package com.dlsc.animatorfx.intellij;

import java.io.IOException;
import java.util.List;

final class EditorLauncher {
    static final EditorLauncher INSTANCE = new EditorLauncher();
    private Process active;

    synchronized Process start(List<String> command) throws IOException {
        if (active != null && active.isAlive()) {
            throw new IOException("An AnimatorFX editor is already running. Close it before opening another file.");
        }
        active = new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        return active;
    }
}
