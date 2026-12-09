package com.dlsc.animatorfx.intellij;

import junit.framework.TestCase;

import java.io.File;
import java.nio.file.Path;

public class EditorCommandTest extends TestCase {
    public void testInstalledEditorAndFileRemainSeparateArguments() {
        var executable = Path.of("editor with spaces");
        var file = Path.of("animation with spaces.afx");
        assertEquals(java.util.List.of(executable.toString(), file.toString()),
                EditorCommand.installed(executable, file));
    }

    public void testBundledEditorUsesIsolatedSessionAndBundledJavaFx() {
        var root = Path.of("plugin root");
        var config = Path.of("session root");
        var file = Path.of("animation.afx");
        var command = EditorCommand.bundled(root, config, file);

        assertTrue(command.contains("-Danimatorfx.configDir=" + config));
        assertTrue(command.contains("-Danimatorfx.sessionLock=" + config.resolve("editor.lock")));
        assertTrue(command.contains(root.resolve("editor").resolve("AnimatorFX-jdeploy.jar")
                + File.pathSeparator + root.resolve("editor").resolve("javafx").resolve("*")));
        assertEquals(file.toString(), command.getLast());
    }
}
