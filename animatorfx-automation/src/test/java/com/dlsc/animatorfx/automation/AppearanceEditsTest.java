package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Effect;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.LayerProperties;
import com.dlsc.animatorfx.model.Mask;
import com.dlsc.animatorfx.model.MotionPath;
import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.PathData;
import com.dlsc.animatorfx.model.Rgba;
import com.dlsc.animatorfx.model.Vec2;
import com.dlsc.animatorfx.model.io.AnimationIO;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AppearanceEditsTest {

    @Test
    void appliesTypedAppearanceEditsAcrossGeometryPaintEffectsAndPath() throws Exception {
        var source = AnimationIO.read(Path.of("../docs/format/examples/pulse.json"));
        var path = new PathData(List.of(new PathData.Contour(List.of(
                new PathData.Vertex(new Vec2(1, 2), Vec2.ZERO, new Vec2(3, 4)),
                new PathData.Vertex(new Vec2(5, 6), new Vec2(-1, 0), Vec2.ZERO)), true)));
        var paint = new Paint.Solid(Rgba.WHITE);
        var blur = new Effect.Blur(Animatable.of(4.0));
        var changed = DocumentEdits.apply(source, List.of(
                new DocumentEdits.SetGeometry("dot", new Geometry.PathGeometry(Animatable.of(path)), 0.2, true),
                new DocumentEdits.SetFill("dot", paint, 0.3, true),
                new DocumentEdits.AddEffect("dot", blur),
                new DocumentEdits.SetTrim("dot", new com.dlsc.animatorfx.model.Trim(
                        Animatable.of(0.1), Animatable.of(0.9), Animatable.of(0.2))),
                new DocumentEdits.SetMotionPath("dot", new MotionPath(path, Animatable.of(0.5), true))
        ));
        var layer = changed.file().animation().layers().getFirst();
        assertEquals(path, LayerProperties.get(layer, "geometry.path").at(0.2));
        assertEquals(paint, LayerProperties.get(layer, "fill").at(0.3));
        assertEquals(blur, layer.base().effects().getFirst());
        assertNotNull(((com.dlsc.animatorfx.model.ShapeLayer) layer).trim());
        assertEquals(path, layer.base().motionPath().path());
        assertTrue(layer.base().motionPath().orientToPath());
    }

    @Test
    void rejectsInvalidAppearanceEditWithoutApplyingEarlierEdits() throws Exception {
        var source = AnimationIO.read(Path.of("../docs/format/examples/pulse.json"));
        var before = source.animation().layers().getFirst();
        assertThrows(AutomationException.class, () -> DocumentEdits.apply(source, List.of(
                new DocumentEdits.SetFill("dot", new Paint.Solid(Rgba.WHITE), 0, false),
                new DocumentEdits.SetMask("dot", new Mask("missing", Mask.Mode.CLIP))
        )));
        var after = source.animation().layers().getFirst();
        assertEquals(before, after);
    }
}
