package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Easing;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.GroupLayer;
import com.dlsc.animatorfx.model.Keyframe;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.LayerProperties;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.Rgba;
import com.dlsc.animatorfx.model.ShapeLayer;
import com.dlsc.animatorfx.model.Vec2;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class LayerEditsTest {

    private static ShapeLayer shape() {
        return new ShapeLayer(LayerBase.create("Dot", 2).withId("dot"),
                new Geometry.Ellipse(Animatable.of(new Vec2(20, 20))),
                Animatable.of(new Paint.Solid(Rgba.BLACK)), null, null);
    }

    @Test
    void equalOrMissingReplacementKeepsTheOriginalDocument() {
        Animation before = Animation.create("test", 100, 100, 2).withLayers(List.of(shape()));
        assertSame(before, LayerEdits.updateLayer(before, "missing", layer -> layer));
        assertSame(before, LayerEdits.updateLayer(before, "dot",
                layer -> layer.withBase(layer.base().withName("Dot"))));
    }

    @Test
    void updatesNestedLayerWithoutChangingItsSibling() {
        GroupLayer group = new GroupLayer(LayerBase.create("Group", 2).withId("group"), List.of(shape()));
        Animation before = Animation.create("test", 100, 100, 2).withLayers(List.of(group));
        Animation after = LayerEdits.updateLayer(before, "dot",
                layer -> layer.withBase(layer.base().withName("Renamed")));
        assertEquals("Renamed", Layers.find(after, "dot").orElseThrow().name());
        assertEquals("Dot", Layers.find(before, "dot").orElseThrow().name());
    }

    @Test
    void updatingAKeyframePreservesItsIdAndEasing() {
        Animatable<Double> opacity = Animatable.keyframed(List.of(new Keyframe<>("key", 1, 0.5, Easing.HOLD)));
        ShapeLayer shape = shape();
        Animation before = Animation.create("test", 100, 100, 2)
                .withLayers(List.of(shape.withBase(shape.base().withOpacity(opacity))));
        Animation after = LayerEdits.setValueAt(before, "dot", "opacity", 1, 0.8, true);
        Keyframe<?> key = LayerProperties.get(Layers.find(after, "dot").orElseThrow(), "opacity").keyframes().getFirst();
        assertEquals("key", key.id());
        assertEquals(Easing.HOLD, key.easing());
        assertEquals(0.8, key.value());
    }
}
