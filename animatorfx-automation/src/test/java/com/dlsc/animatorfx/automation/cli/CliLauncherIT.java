package com.dlsc.animatorfx.automation.cli;

import com.dlsc.animatorfx.model.io.Json;
import com.dlsc.animatorfx.model.io.AnimationIO;
import com.dlsc.animatorfx.model.Layers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;

class CliLauncherIT {

    @TempDir
    Path directory;

    @Test
    void packagedLauncherRunsFileCommandsAndRespectsApproval() throws Exception {
        Path launcher = unpack();
        Path input = directory.resolve("animation with spaces.json");
        Files.copy(Path.of("../docs/format/examples/pulse.json"), input);
        byte[] source = Files.readAllBytes(input);
        assertEquals(Boolean.TRUE, ((Map<?, ?>) Json.parse(run(launcher, "validate", input.toString()))).get("valid"));
        assertEquals(1.0, ((Map<?, ?>) Json.parse(run(launcher, "inspect", input.toString()))).get("layerCount"));
        Path edits = directory.resolve("edits with spaces.json");
        Files.writeString(edits, "[{\"kind\":\"renameLayer\",\"id\":\"dot\",\"name\":\"Indicator\"}]");
        run(launcher, "edit", input.toString(), "--operations", edits.toString());
        assertArrayEquals(source, Files.readAllBytes(input));
        run(launcher, "edit", input.toString(), "--operations", edits.toString(), "--yes");
        assertEquals("Indicator", Layers.find(AnimationIO.read(input).animation(), "dot").orElseThrow().name());
    }

    @Test
    void packagedLauncherBoundsSourceArchiveExpansionAndOperationsBeforeWriting() throws Exception {
        Path launcher = unpack();
        Path validSource = directory.resolve("valid.json");
        Files.copy(Path.of("../docs/format/examples/pulse.json"), validSource);
        byte[] validBefore = Files.readAllBytes(validSource);

        Path oversizedSource = sparseFile(directory.resolve("oversized.json"), 64L * 1024 * 1024 + 1);
        byte[] oversizedSourceBefore = Files.readAllBytes(oversizedSource);
        assertResourceLimit(execute(launcher, "validate", oversizedSource.toString()));
        assertArrayEquals(oversizedSourceBefore, Files.readAllBytes(oversizedSource));

        Path expandedArchive = directory.resolve("expanded.afx");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(expandedArchive))) {
            zip.putNextEntry(new ZipEntry("animation.json"));
            byte[] block = new byte[8192];
            long remaining = 129L * 1024 * 1024;
            while (remaining > 0) {
                int count = (int) Math.min(block.length, remaining);
                zip.write(block, 0, count);
                remaining -= count;
            }
            zip.closeEntry();
        }
        byte[] archiveBefore = Files.readAllBytes(expandedArchive);
        Path output = directory.resolve("must-not-exist.png");
        assertResourceLimit(execute(launcher, "render", expandedArchive.toString(), "--time", "0",
                "--output", output.toString()));
        assertArrayEquals(archiveBefore, Files.readAllBytes(expandedArchive));
        assertFalse(Files.exists(output));

        Path oversizedOperations = sparseFile(directory.resolve("oversized-operations.json"),
                4L * 1024 * 1024 + 1);
        byte[] operationsBefore = Files.readAllBytes(oversizedOperations);
        assertResourceLimit(execute(launcher, "edit", validSource.toString(), "--operations",
                oversizedOperations.toString(), "--yes"));
        assertArrayEquals(operationsBefore, Files.readAllBytes(oversizedOperations));
        assertArrayEquals(validBefore, Files.readAllBytes(validSource));
    }

    private Path unpack() throws Exception {
        Path archive = Path.of(System.getProperty("cli.archive", "target/animatorfx-automation-1.0-SNAPSHOT-cli.zip"));
        assertTrue(Files.isRegularFile(archive), "CLI distribution must be assembled before integration tests");
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                Path target = directory.resolve(entry.getName()).normalize();
                assertTrue(target.startsWith(directory));
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(zip, target);
                }
            }
        }
        boolean windows = System.getProperty("os.name").startsWith("Windows");
        Path launcher = directory.resolve(windows ? "bin/animatorfx.cmd" : "bin/animatorfx");
        if (!windows) assertTrue(launcher.toFile().setExecutable(true));
        return launcher;
    }

    private String run(Path launcher, String... args) throws Exception {
        CliResult result = execute(launcher, args);
        assertEquals(0, result.exitCode(), result.stderr());
        return result.stdout();
    }

    private CliResult execute(Path launcher, String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        if (System.getProperty("os.name").startsWith("Windows")) {
            command.add("cmd.exe");
            command.add("/d");
            command.add("/c");
        }
        command.add(launcher.toString());
        command.addAll(java.util.List.of(args));
        Process process = new ProcessBuilder(command).start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        String error = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        return new CliResult(process.exitValue(), output, error);
    }

    private void assertResourceLimit(CliResult result) throws Exception {
        assertEquals(6, result.exitCode(), result.stderr());
        String diagnostic = result.stderr().lines()
                .filter(line -> !line.startsWith("Picked up JAVA_TOOL_OPTIONS:"))
                .collect(java.util.stream.Collectors.joining("\n"));
        assertEquals("RESOURCE_LIMIT", ((Map<?, ?>) Json.parse(diagnostic)).get("error"));
    }

    private static Path sparseFile(Path path, long size) throws Exception {
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            channel.position(size - 1);
            channel.write(ByteBuffer.wrap(new byte[]{0}));
        }
        return path;
    }

    private record CliResult(int exitCode, String stdout, String stderr) {
    }
}
