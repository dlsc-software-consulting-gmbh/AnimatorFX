package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Easing;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.Keyframe;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.LayerProperties;
import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.Rgba;
import com.dlsc.animatorfx.model.ShapeLayer;
import com.dlsc.animatorfx.model.Vec2;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class KeyframeOperationsTest {
    @Test
    void addsSampledKeyframeWithoutReplacingExistingIdentity() {
        Animation source = animation();
        Animation added = KeyframeOperations.add(source, "dot", "opacity", 0.5);
        var keys = LayerProperties.get(added.layers().getFirst(), "opacity").keyframes();
        assertEquals(3, keys.size());
        assertEquals(0.5, (Double) keys.get(1).value(), 0.00001);
        assertEquals("start", keys.getFirst().id());
        assertSame(added, KeyframeOperations.add(added, "dot", "opacity", 0.5));
        assertEquals(2, LayerProperties.get(source.layers().getFirst(), "opacity").keyframes().size());
    }

    @Test
    void movingOntoExistingKeyframeKeepsMovedIdentityAndValue() {
        var ref = new KeyframeOperations.Ref("dot", "opacity", "start");
        Animation moved = KeyframeOperations.move(animation(), List.of(ref), 1);
        var keys = LayerProperties.get(moved.layers().getFirst(), "opacity").keyframes();
        assertEquals(1, keys.size());
        assertEquals("start", keys.getFirst().id());
        assertEquals(1, keys.getFirst().time());
        assertEquals(0.0, keys.getFirst().value());
    }

    @Test
    void easingAndRemovalUseKeyframeIdsNotDisplayNames() {
        var ref = new KeyframeOperations.Ref("dot", "opacity", "start");
        Animation eased = KeyframeOperations.easing(animation(), List.of(ref), Easing.HOLD);
        assertEquals(Easing.HOLD, LayerProperties.get(eased.layers().getFirst(), "opacity").keyframes().getFirst().easing());
        Animation removed = KeyframeOperations.remove(eased, List.of(ref));
        var keys = LayerProperties.get(removed.layers().getFirst(), "opacity").keyframes();
        assertEquals(1, keys.size());
        assertEquals("end", keys.getFirst().id());
    }

    private Animation animation() {
        var opacity = Animatable.keyframed(List.of(new Keyframe<>("start", 0, 0.0, Easing.LINEAR),
                new Keyframe<>("end", 1, 1.0, Easing.LINEAR)));
        var layer = new ShapeLayer(LayerBase.create("Dot", 2).withId("dot").withOpacity(opacity),
                new Geometry.Ellipse(Animatable.of(new Vec2(20, 20))),
                Animatable.of(new Paint.Solid(Rgba.BLACK)), null, null);
        return Animation.create("test", 100, 100, 2).withLayers(List.of(layer));
    }
}
