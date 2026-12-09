package com.dlsc.animatorfx.automation.cli;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.io.AnimationIO;
import com.dlsc.animatorfx.model.io.Json;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AnimatorCliTest {

    @TempDir
    Path directory;

    private Path document() throws Exception {
        Path path = directory.resolve("example with spaces.json");
        Files.writeString(path, """
                {"formatVersion":4,"width":100,"height":100,"duration":2,
                 "layers":[{"type":"shape","id":"dot","name":"Dot",
                 "geometry":{"type":"ellipse","size":[20,20]},
                 "fill":{"type":"solid","color":"#000000"}}]}
                """);
        return path;
    }

    private record Run(int code, String out, String err) {
    }

    private Run run(String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = AnimatorCli.run(args, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
        return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    @Test
    void inspectAndValidateProduceJson() throws Exception {
        Path path = document();
        Run inspect = run("inspect", path.toString());
        assertEquals(0, inspect.code());
        Map<?, ?> summary = (Map<?, ?>) Json.parse(inspect.out());
        assertEquals(1.0, summary.get("layerCount"));
        assertEquals(0, run("inspect", path.toString(), "--document").code());
        assertEquals(Boolean.TRUE, ((Map<?, ?>) Json.parse(run("validate", path.toString()).out())).get("valid"));
    }

    @Test
    void editIsDryRunUnlessExplicitlyApproved() throws Exception {
        Path path = document();
        Path operations = directory.resolve("operations.json");
        Files.writeString(operations, """
                [{"kind":"renameLayer","id":"dot","name":"Indicator"},
                 {"kind":"setValue","id":"dot","property":"opacity","time":0,"value":0.5,"autoKey":false}]
                """);
        byte[] before = Files.readAllBytes(path);
        Run preview = run("edit", path.toString(), "--operations", operations.toString());
        assertEquals(0, preview.code());
        assertArrayEquals(before, Files.readAllBytes(path));
        assertEquals(Boolean.FALSE, ((Map<?, ?>) Json.parse(preview.out())).get("written"));
        Run apply = run("edit", path.toString(), "--operations", operations.toString(), "--yes");
        assertEquals(0, apply.code());
        assertTrue(apply.err().contains("unknown"));
        assertEquals("Indicator", Layers.find(AnimationIO.read(path).animation(), "dot").orElseThrow().name());
    }

    @Test
    void reportsArgumentAndNativeDocumentErrorsWithoutWriting() throws Exception {
        Path path = document();
        assertEquals(2, run("edit", path.toString()).code());
        byte[] before = Files.readAllBytes(path);
        Path operations = directory.resolve("bad.json");
        Files.writeString(operations, "[{\"kind\":\"renameLayer\",\"id\":\"missing\",\"name\":\"No\"}]");
        assertEquals(3, run("edit", path.toString(), "--operations", operations.toString(), "--yes").code());
        assertArrayEquals(before, Files.readAllBytes(path));
        Files.writeString(path, "{\"formatVersion\":4,\"width\":\"wide\",\"height\":100,\"duration\":2}");
        Run invalid = run("validate", path.toString());
        assertEquals(3, invalid.code());
        assertTrue(invalid.err().contains("width"));
    }

    @Test
    void renderWritesPngButNeverOverwritesAnExistingOutput() throws Exception {
        Path path = document();
        Path output = directory.resolve("frame.png");
        Run rendered = run("render", path.toString(), "--time", "0", "--output", output.toString(), "--max-size", "50");
        assertEquals(0, rendered.code(), rendered.err());
        byte[] png = Files.readAllBytes(output);
        assertEquals((byte) 0x89, png[0]);
        assertEquals(6, run("render", path.toString(), "--time", "0", "--output", output.toString()).code());
        assertArrayEquals(png, Files.readAllBytes(output));
        Path invalid = directory.resolve("invalid.png");
        assertEquals(3, run("render", path.toString(), "--time", "NaN", "--output", invalid.toString()).code());
        assertFalse(Files.exists(invalid));
    }

    @Test
    void createWritesValidDefaultNativeAnimation() throws Exception {
        Path output = directory.resolve("New Scene.afx");

        Run created = run("create", output.toString());

        assertEquals(0, created.code(), created.err());
        Animation animation = AnimationIO.read(output).animation();
        assertEquals("New Scene", animation.name());
        assertEquals(800.0, animation.width(), 0.0);
        assertEquals(600.0, animation.height(), 0.0);
        assertEquals(3.0, animation.duration(), 0.0);
        assertEquals(60.0, animation.frameRate(), 0.0);
        assertTrue(animation.layers().isEmpty());
    }

    @Test
    void createNeverOverwritesAnExistingFile() throws Exception {
        Path output = directory.resolve("Existing.afx");
        byte[] original = {1, 2, 3};
        Files.write(output, original);

        Run created = run("create", output.toString());

        assertEquals(6, created.code());
        assertArrayEquals(original, Files.readAllBytes(output));
    }
}
