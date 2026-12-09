package com.dlsc.animatorfx.intellij;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

final class ProcessExecutor implements AutomationRunner.Executor {
    private static final int MAX_OUTPUT = 1024 * 1024;
    private final List<String> command;
    private final Path temporaryDirectory;

    ProcessExecutor(List<String> command, Path temporaryDirectory) {
        this.command = List.copyOf(command);
        this.temporaryDirectory = temporaryDirectory;
    }

    @Override
    public AutomationRunner.CommandResult execute(List<String> arguments) throws IOException, InterruptedException {
        Path stdout = Files.createTempFile(temporaryDirectory, "afx-out-", ".txt");
        Path stderr = null;
        try {
            stderr = Files.createTempFile(temporaryDirectory, "afx-err-", ".txt");
            List<String> fullCommand = new ArrayList<>(command);
            fullCommand.addAll(arguments);
            Process process = new ProcessBuilder(fullCommand)
                    .redirectOutput(stdout.toFile()).redirectError(stderr.toFile()).start();
            try {
                if (!process.waitFor(60, TimeUnit.SECONDS)) {
                    throw new IOException("AnimatorFX automation timed out");
                }
                return new AutomationRunner.CommandResult(process.exitValue(), read(stdout), read(stderr));
            } finally {
                if (process.isAlive()) {
                    process.destroyForcibly();
                    process.waitFor();
                }
            }
        } finally {
            Files.deleteIfExists(stdout);
            if (stderr != null) {
                Files.deleteIfExists(stderr);
            }
        }
    }

    private static String read(Path file) throws IOException {
        try (var input = Files.newInputStream(file)) {
            byte[] data = input.readNBytes(MAX_OUTPUT + 1);
            if (data.length > MAX_OUTPUT) {
                throw new IOException("AnimatorFX automation output is too large");
            }
            return new String(data, StandardCharsets.UTF_8);
        }
    }
}
