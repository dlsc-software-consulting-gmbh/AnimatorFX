package com.dlsc.animatorfx.intellij;

import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.extensions.PluginId;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

final class PluginRuntime {
    private PluginRuntime() {
    }

    static Path root() throws IOException {
        var descriptor = PluginManagerCore.getPlugin(PluginId.getId("com.dlsc.animatorfx.companion"));
        if (descriptor == null) {
            throw new IOException("AnimatorFX plugin installation not found");
        }
        return descriptor.getPluginPath();
    }

    static ProcessExecutor automation(Path root, Path temporaryDirectory) {
        String java = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        return new ProcessExecutor(List.of(root.resolve("runtime").resolve("bin").resolve(java).toString(),
                "--enable-native-access=javafx.graphics",
                "--module-path", root.resolve("automation").resolve("lib").toString(),
                "-m", "com.dlsc.animatorfx.automation/com.dlsc.animatorfx.automation.cli.Main"),
                temporaryDirectory);
    }
}
