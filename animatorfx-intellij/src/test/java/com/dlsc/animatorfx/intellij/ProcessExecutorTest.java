package com.dlsc.animatorfx.intellij;

import junit.framework.TestCase;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class ProcessExecutorTest extends TestCase {
    public void testCapturesProcessExitAndDiagnostic() throws Exception {
        Path directory = Files.createTempDirectory("afx-process-test");
        try {
            String executable = Path.of(System.getProperty("java.home"), "bin",
                    System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java").toString();
            var result = new ProcessExecutor(List.of(executable), directory).execute(List.of("-version"));

            assertEquals(0, result.exitCode());
            assertTrue(result.error().contains("version"));
            try (var files = Files.list(directory)) {
                assertEquals(0, files.count());
            }
        } finally {
            Files.delete(directory);
        }
    }
}
