package com.dlsc.animatorfx.intellij;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

final class EditorCommand {
    private EditorCommand() {
    }

    static List<String> installed(Path executable, Path file) {
        return List.of(executable.toString(), file.toString());
    }

    static List<String> bundled(Path root, Path config, Path file) {
        String java = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        String classpath = root.resolve("editor").resolve("AnimatorFX-jdeploy.jar")
                + File.pathSeparator + root.resolve("editor").resolve("javafx").resolve("*");
        return List.of(root.resolve("runtime").resolve("bin").resolve(java).toString(),
                "--enable-native-access=ALL-UNNAMED", "-Danimatorfx.configDir=" + config,
                "-Danimatorfx.sessionLock=" + config.resolve("editor.lock"),
                "-cp", classpath, "com.dlsc.animatorfx.editor.Launcher", file.toString());
    }
}
