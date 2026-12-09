package com.dlsc.animatorfx.intellij;

import junit.framework.TestCase;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class EditorLauncherTest extends TestCase {
    public void testLaunchPreservesArgumentsAndRejectsAnotherLiveEditor() throws Exception {
        Path directory = Files.createTempDirectory("afx-launch-test");
        Path source = directory.resolve("LaunchProbe.java");
        Path output = directory.resolve("output.txt");
        Files.writeString(source, """
                import java.nio.file.*;
                public class LaunchProbe {
                    public static void main(String[] args) throws Exception {
                        Files.writeString(Path.of(args[0]), args[1]);
                        Thread.sleep(30000);
                    }
                }
                """);
        String java = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java").toString();
        var launcher = new EditorLauncher();
        Process process = null;
        try {
            process = launcher.start(List.of(java, source.toString(), output.toString(), "file with spaces.afx"));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (!Files.exists(output) && System.nanoTime() < deadline && process.isAlive()) {
                Thread.sleep(25);
            }
            assertEquals("file with spaces.afx", Files.readString(output));
            try {
                launcher.start(List.of(java, "-version"));
                fail("A second editor must not start while the first is running");
            } catch (IOException expected) {
                assertTrue(expected.getMessage().contains("already running"));
            }
        } finally {
            if (process != null) {
                process.destroyForcibly();
                process.waitFor();
            }
            Files.deleteIfExists(output);
            Files.deleteIfExists(source);
            Files.delete(directory);
        }
    }
}
