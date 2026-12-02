package com.dlsc.animatorfx.model.io;

import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.PathData;
import com.dlsc.animatorfx.model.PropertyRef.ValueType;
import com.dlsc.animatorfx.model.Rgba;
import com.dlsc.animatorfx.model.Vec2;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NativeValueJsonTest {
    @Test
    void nativePropertyValuesRoundTripWithoutAModelSpecificJsonDialect() throws Exception {
        Map<ValueType, Object> values = Map.of(
                ValueType.NUMBER, 2.5,
                ValueType.VEC2, new Vec2(3, 4),
                ValueType.COLOR, Rgba.parse("#12ABCD80"),
                ValueType.PAINT, new Paint.LinearGradient(Vec2.ZERO, new Vec2(10, 20),
                        List.of(new Paint.Stop(0, Rgba.BLACK), new Paint.Stop(1, Rgba.WHITE))),
                ValueType.PATH, new PathData(List.of(new PathData.Contour(List.of(
                        new PathData.Vertex(new Vec2(1, 2), new Vec2(-1, 0), new Vec2(2, 0))), true))));
        for (var entry : values.entrySet()) {
            Object tree = AnimationJson.valueToJson(entry.getKey(), entry.getValue());
            assertEquals(entry.getValue(), AnimationJson.valueFromJson(entry.getKey(),
                    Json.parse(JsonWriter.write(tree))));
        }
        assertEquals(Map.of("type", "solid", "color", "#000000FF"),
                AnimationJson.valueToJson(ValueType.PAINT, new Paint.Solid(Rgba.BLACK)));
    }

    @Test
    void rejectsWrongTypesAndMalformedNativeValues() {
        assertThrows(AnimationFormatException.class, () -> AnimationJson.valueFromJson(ValueType.NUMBER, "bad"));
        assertThrows(AnimationFormatException.class, () -> AnimationJson.valueFromJson(ValueType.VEC2, List.of(1)));
        assertThrows(AnimationFormatException.class, () -> AnimationJson.valueFromJson(ValueType.COLOR, "#XX0000"));
        assertThrows(AnimationFormatException.class, () -> AnimationJson.valueFromJson(ValueType.PAINT,
                Map.of("type", "linear", "start", List.of(0, 0))));
        assertThrows(AnimationFormatException.class, () -> AnimationJson.valueFromJson(ValueType.PATH,
                Map.of("contours", List.of(Map.of("v", List.of(List.of(1, 2, 3)))))));
    }
}
