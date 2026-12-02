package com.dlsc.animatorfx.model.io;

import com.networknt.schema.InputFormat;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion.VersionFlag;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormatContractTest {

    private static JsonSchema schema() throws Exception {
        Path path = Path.of("..", "docs", "format", "animation-v4.schema.json");
        assertTrue(Files.exists(path), "Published schema is missing: " + path);
        return JsonSchemaFactory.getInstance(VersionFlag.V202012).getSchema(Files.readString(path));
    }

    @Test
    void acceptsMinimalDocumentAndWriterOutput() throws Exception {
        JsonSchema schema = schema();
        String minimal = "{\"formatVersion\":4,\"width\":100,\"height\":100,\"duration\":2}";
        assertTrue(schema.validate(minimal, InputFormat.JSON).isEmpty());
        String kitchenSink = JsonWriter.write(AnimationJson.toJson(KitchenSink.animation()));
        assertTrue(schema.validate(kitchenSink, InputFormat.JSON).isEmpty());
        assertDoesNotThrow(() -> AnimationJson.fromJson(Json.parse(minimal)));
    }

    @Test
    void rejectsWrongStructuralTypesButAllowsUnknownMembers() throws Exception {
        JsonSchema schema = schema();
        String invalid = "{\"formatVersion\":4,\"width\":\"wide\",\"height\":100,\"duration\":2}";
        String extensible = "{\"formatVersion\":4,\"width\":100,\"height\":100,\"duration\":2,\"future\":true}";
        assertFalse(schema.validate(invalid, InputFormat.JSON).isEmpty());
        assertTrue(schema.validate(extensible, InputFormat.JSON).isEmpty());
        assertThrows(AnimationFormatException.class, () -> AnimationJson.fromJson(Json.parse(invalid)));
        assertDoesNotThrow(() -> AnimationJson.fromJson(Json.parse(extensible)));
    }

    @Test
    void checksStructuralVariantsWithoutRejectingReaderDefaults() throws Exception {
        JsonSchema schema = schema();
        String[] valid = {
                "\"width\":0,\"height\":0,\"duration\":0,\"name\":null,\"layers\":null",
                "\"width\":10,\"height\":10,\"duration\":1,\"background\":\"#aabbcc\"",
                "\"width\":10,\"height\":10,\"duration\":1,\"background\":\"#１２３４５６\"",
                "\"width\":10,\"height\":10,\"duration\":1,\"layers\":[{\"type\":\"group\",\"children\":[{\"type\":\"shape\",\"geometry\":{\"type\":\"ellipse\",\"size\":[2,3]}}]}]",
                "\"width\":10,\"height\":10,\"duration\":1,\"layers\":[{\"type\":\"shape\",\"geometry\":{\"type\":\"rect\",\"size\":{\"keyframes\":[{\"t\":0,\"v\":[2,3],\"e\":[0.2,0,0.8,1]}]}}}]",
                "\"width\":10,\"height\":10,\"duration\":1,\"assets\":[{\"id\":\"v\",\"kind\":\"video\",\"path\":\"assets/v.mp4\"}],\"layers\":[{\"type\":\"video\",\"asset\":\"v\",\"width\":5,\"height\":5}]"
        };
        String[] invalid = {
                "\"width\":10,\"height\":10,\"duration\":1,\"background\":\"red\"",
                "\"width\":10,\"height\":10,\"duration\":1,\"layers\":[{\"type\":\"unknown\"}]",
                "\"width\":10,\"height\":10,\"duration\":1,\"layers\":[{\"type\":\"shape\",\"geometry\":{\"type\":\"ellipse\",\"size\":[1]}}]",
                "\"width\":10,\"height\":10,\"duration\":1,\"layers\":[{\"type\":\"shape\",\"geometry\":{\"type\":\"ellipse\",\"size\":{\"keyframes\":[]}}}]",
                "\"width\":10,\"height\":10,\"duration\":1,\"layers\":[{\"type\":\"shape\",\"geometry\":{\"type\":\"ellipse\",\"size\":{\"keyframes\":[{\"t\":0,\"v\":[1,2],\"e\":\"bad\"}]}}}]",
                "\"width\":10,\"height\":10,\"duration\":1,\"assets\":[{\"id\":\"a\",\"kind\":\"audio\",\"path\":\"assets/a.wav\"}],\"layers\":[{\"type\":\"audio\",\"asset\":\"a\",\"clipOffset\":-1}]",
                "\"width\":10,\"height\":10,\"duration\":1,\"stateMachines\":[{\"name\":\"m\",\"initialState\":\"s\",\"states\":\"bad\"}]",
                "\"width\":10,\"height\":10,\"duration\":1,\"assets\":[{\"id\":\"v\",\"kind\":\"video\",\"path\":\"assets/v.mp4\"}],\"layers\":[{\"type\":\"video\",\"asset\":\"v\",\"width\":0,\"height\":5}]"
        };
        for (String members : valid) {
            String json = "{\"formatVersion\":4," + members + "}";
            assertTrue(schema.validate(json, InputFormat.JSON).isEmpty(), json);
            assertDoesNotThrow(() -> AnimationJson.fromJson(Json.parse(json)), json);
        }
        for (String members : invalid) {
            String json = "{\"formatVersion\":4," + members + "}";
            assertFalse(schema.validate(json, InputFormat.JSON).isEmpty(), json);
            assertThrows(AnimationFormatException.class, () -> AnimationJson.fromJson(Json.parse(json)), json);
        }
    }

    @Test
    void semanticAssetReferencesRequireNativeValidation() throws Exception {
        String json = """
                {"formatVersion":4,"width":10,"height":10,"duration":1,
                 "layers":[{"type":"image","asset":"missing","width":1,"height":1}]}
                """;
        assertTrue(schema().validate(json, InputFormat.JSON).isEmpty());
        assertThrows(AnimationFormatException.class, () -> AnimationJson.fromJson(Json.parse(json)));
    }

    @Test
    void publishedExamplesLoadValidateAndRoundTrip() throws Exception {
        JsonSchema schema = schema();
        Path examples = Path.of("..", "docs", "format", "examples");
        for (String name : new String[] {"pulse.json", "group.json", "state-machine.json"}) {
            Path path = examples.resolve(name);
            assertTrue(Files.exists(path), "Published example is missing: " + path);
            String text = Files.readString(path);
            assertTrue(schema.validate(text, InputFormat.JSON).isEmpty(), name);
            AnimationFile file = AnimationIO.read(path);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            AnimationIO.write(file, bytes);
            AnimationFile restored = AnimationIO.read(new ByteArrayInputStream(bytes.toByteArray()));
            assertEquals(file.animation(), restored.animation(), name);
        }
    }

    @Test
    void assetBearingSampleRoundTripsAndItsNativeJsonMatchesSchema() throws Exception {
        Path path = Path.of("..", "animatorfx-samples", "animations", "success.afx");
        AnimationFile file = AnimationIO.read(path);
        assertFalse(file.assets().isEmpty());
        String json = JsonWriter.write(AnimationJson.toJson(file.animation()));
        assertTrue(schema().validate(json, InputFormat.JSON).isEmpty());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        AnimationIO.write(file, bytes);
        AnimationFile restored = AnimationIO.read(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(file.animation(), restored.animation());
        assertEquals(file.assets().keySet(), restored.assets().keySet());
        for (String id : file.assets().keySet()) {
            assertArrayEquals(file.assets().get(id), restored.assets().get(id), id);
        }
    }

    @Test
    void olderVersionsRemainReadableButAreNotVersionFourSchema() throws Exception {
        for (int version = 1; version <= 3; version++) {
            String json = "{\"formatVersion\":" + version + ",\"width\":100,\"height\":100,\"duration\":2}";
            assertDoesNotThrow(() -> AnimationJson.fromJson(Json.parse(json)));
            assertFalse(schema().validate(json, InputFormat.JSON).isEmpty());
        }
    }
}
