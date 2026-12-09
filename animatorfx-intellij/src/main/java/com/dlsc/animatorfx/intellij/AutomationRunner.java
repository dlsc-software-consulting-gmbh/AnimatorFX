package com.dlsc.animatorfx.intellij;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

final class AutomationRunner {
    @FunctionalInterface
    interface Executor {
        CommandResult execute(List<String> arguments) throws IOException, InterruptedException;
    }

    record CommandResult(int exitCode, String output, String error) {
    }

    record Inspection(String metadata, String validation, byte[] preview, String previewError) {
    }

    private final Executor executor;
    private final Path temporaryDirectory;

    AutomationRunner(Executor executor, Path temporaryDirectory) {
        this.executor = executor;
        this.temporaryDirectory = temporaryDirectory;
    }

    Inspection inspect(Path file) throws IOException, InterruptedException {
        CommandResult metadata = executor.execute(List.of("inspect", file.toString()));
        if (metadata.exitCode() != 0) {
            throw new IOException(diagnostic(metadata));
        }
        CommandResult validation = executor.execute(List.of("validate", file.toString()));
        if (validation.exitCode() != 0) {
            throw new IOException(diagnostic(validation));
        }
        try {
            Path directory = Files.createTempDirectory(temporaryDirectory, "afx-preview-");
            Path output = directory.resolve("frame.png");
            try {
                CommandResult rendered = executor.execute(List.of("render", file.toString(), "--time", "0",
                        "--output", output.toString(), "--max-size", "512"));
                if (rendered.exitCode() != 0) {
                    return new Inspection(metadata.output(), validation.output(), null, diagnostic(rendered));
                }
                return new Inspection(metadata.output(), validation.output(), Files.readAllBytes(output), null);
            } finally {
                Files.deleteIfExists(output);
                Files.deleteIfExists(directory);
            }
        } catch (IOException e) {
            return new Inspection(metadata.output(), validation.output(), null,
                    e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    private static String diagnostic(CommandResult result) {
        return result.error().isBlank() ? "Automation exited with code " + result.exitCode() : result.error().trim();
    }
}
