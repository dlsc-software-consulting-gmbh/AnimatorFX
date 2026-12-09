package com.dlsc.animatorfx.editor;

import com.dlsc.animatorfx.editor.audio.AudioDiagnosis;
import javafx.application.Application;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Starts the editor from a plain class, so that it also runs from the class path, where the JVM
 * refuses a main class that extends {@code Application}.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        if (AudioDiagnosis.requested(args)) {
            System.exit(AudioDiagnosis.run(System.out));
        }
        String lockPath = System.getProperty("animatorfx.sessionLock");
        if (lockPath == null || lockPath.isBlank()) {
            Application.launch(AnimatorApp.class, args);
            return;
        }
        try (EditorSessionLock ignored = EditorSessionLock.acquire(Path.of(lockPath))) {
            Application.launch(AnimatorApp.class, args);
        } catch (IOException e) {
            System.err.println("Could not start AnimatorFX: " + e.getMessage());
            System.exit(1);
        }
    }
}
