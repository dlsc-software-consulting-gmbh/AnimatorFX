package com.dlsc.animatorfx.intellij;

import junit.framework.TestCase;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class AutomationRunnerTest extends TestCase {
    public void testInspectReturnsMetadataAndPreview() throws Exception {
        Path directory = Files.createTempDirectory("afx-runner-test");
        try {
            var runner = new AutomationRunner(arguments -> {
                switch (arguments.get(0)) {
                    case "inspect" -> {
                        return new AutomationRunner.CommandResult(0, "{\"name\":\"Pulse\"}", "");
                    }
                    case "validate" -> {
                        return new AutomationRunner.CommandResult(0, "{\"valid\":true}", "");
                    }
                    case "render" -> {
                        int index = arguments.indexOf("--output");
                        Files.write(Path.of(arguments.get(index + 1)), new byte[]{1, 2, 3});
                        return new AutomationRunner.CommandResult(0, "{}", "");
                    }
                    default -> throw new AssertionError(arguments);
                }
            }, directory);

            var result = runner.inspect(directory.resolve("animation.afx"));
            assertEquals("{\"name\":\"Pulse\"}", result.metadata());
            assertEquals("{\"valid\":true}", result.validation());
            assertEquals(3, result.preview().length);
            assertNull(result.previewError());
            try (var files = Files.list(directory)) {
                assertEquals(0, files.count());
            }
        } finally {
            Files.delete(directory);
        }
    }

    public void testUnsupportedPreviewPreservesMetadata() throws Exception {
        Path directory = Files.createTempDirectory("afx-runner-test");
        try {
            var runner = new AutomationRunner(arguments -> switch (arguments.get(0)) {
                case "inspect" -> new AutomationRunner.CommandResult(0, "{\"name\":\"Video\"}", "");
                case "validate" -> new AutomationRunner.CommandResult(0, "{\"valid\":true}", "");
                case "render" -> new AutomationRunner.CommandResult(4, "", "Video is unsupported");
                default -> throw new AssertionError(arguments);
            }, directory);

            var result = runner.inspect(directory.resolve("video.afx"));
            assertEquals("{\"name\":\"Video\"}", result.metadata());
            assertEquals("{\"valid\":true}", result.validation());
            assertNull(result.preview());
            assertEquals("Video is unsupported", result.previewError());
        } finally {
            Files.delete(directory);
        }
    }

    public void testRenderFailurePreservesMetadataAndCleansUp() throws Exception {
        Path directory = Files.createTempDirectory("afx-runner-test");
        try {
            var runner = new AutomationRunner(arguments -> switch (arguments.get(0)) {
                case "inspect" -> new AutomationRunner.CommandResult(0, "{\"name\":\"Pulse\"}", "");
                case "validate" -> new AutomationRunner.CommandResult(0, "{\"valid\":true}", "");
                case "render" -> throw new IOException("Render timed out");
                default -> throw new AssertionError(arguments);
            }, directory);

            var result = runner.inspect(directory.resolve("animation.afx"));
            assertEquals("{\"name\":\"Pulse\"}", result.metadata());
            assertEquals("{\"valid\":true}", result.validation());
            assertNull(result.preview());
            assertEquals("Render timed out", result.previewError());
            try (var files = Files.list(directory)) {
                assertEquals(0, files.count());
            }
        } finally {
            Files.delete(directory);
        }
    }
}
