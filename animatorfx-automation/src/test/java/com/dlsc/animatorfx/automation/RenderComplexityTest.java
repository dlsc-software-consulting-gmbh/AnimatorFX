package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.Easing;
import com.dlsc.animatorfx.model.Effect;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.ImageLayer;
import com.dlsc.animatorfx.model.Keyframe;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.PathData;
import com.dlsc.animatorfx.model.Rgba;
import com.dlsc.animatorfx.model.ShapeLayer;
import com.dlsc.animatorfx.model.TextLayer;
import com.dlsc.animatorfx.model.Vec2;
import com.dlsc.animatorfx.model.io.AnimationFile;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RenderComplexityTest {

    @Test
    void refusesProceduralExpansionBeforeImageDecodingOrEvaluation() {
        assertBudget(List.of(shape(new Geometry.Polygon(Integer.MAX_VALUE, Animatable.of(10.0)))));
        assertBudget(List.of(shape(new Geometry.Star(1_500_000_000, Animatable.of(10.0), Animatable.of(5.0)))));
    }

    @Test
    void countsGeometryAcrossLayersRatherThanOnlyPerShape() {
        var polygon = new Geometry.Polygon(60_000, Animatable.of(10.0));
        assertBudget(List.of(shape(polygon), shape(polygon)));
    }

    @Test
    void boundsPathGradientAndTextWorkBeforeNativeGraphics() {
        var vertex = new PathData.Vertex(Vec2.ZERO, Vec2.ZERO, Vec2.ZERO);
        var path = new PathData(List.of(new PathData.Contour(Collections.nCopies(100_001, vertex), true)));
        assertBudget(List.of(shape(new Geometry.PathGeometry(Animatable.of(path)))));
        var gradient = new Paint.LinearGradient(Vec2.ZERO, new Vec2(10, 10),
                Collections.nCopies(100_001, new Paint.Stop(0, Rgba.BLACK)));
        assertBudget(List.of(shape(new Geometry.Polygon(3, Animatable.of(10.0))).withFill(Animatable.of(gradient))));
        assertBudget(List.of(new TextLayer(LayerBase.create("text", 1), "x".repeat(100_001),
                "System", null, Animatable.of(14.0), TextLayer.Weight.NORMAL, false, TextLayer.Align.LEFT,
                Animatable.of(new Paint.None()), null)));
    }

    @Test
    void boundsLayersEffectsAndKeyframeTraversal() {
        List<Layer> layers = IntStream.range(0, 4097)
                .mapToObj(i -> (Layer) shape(new Geometry.Polygon(3, Animatable.of(10.0)))).toList();
        assertBudget(layers);
        var shape = shape(new Geometry.Polygon(3, Animatable.of(10.0)));
        assertBudget(List.of(shape.withBase(shape.base().withEffects(
                Collections.nCopies(65, new Effect.Blur(Animatable.of(1.0)))))));
        var keys = IntStream.range(0, 100_001).mapToObj(i ->
                new Keyframe<>("key" + i, i / 100_001.0, 10.0, Easing.LINEAR)).toList();
        assertBudget(List.of(shape.withGeometry(new Geometry.Polygon(3, Animatable.keyframed(keys)))));
    }

    private static ShapeLayer shape(Geometry geometry) {
        return new ShapeLayer(LayerBase.create("shape", 1), geometry, Animatable.of(new Paint.None()), null, null);
    }

    private static void assertBudget(List<Layer> content) {
        var layers = new ArrayList<>(content);
        layers.add(new ImageLayer(LayerBase.create("invalid image", 1), "invalid", 1, 1));
        var animation = Animation.create("complexity", 32, 32, 1).withLayers(layers)
                .withAssets(List.of(new Asset("invalid", Asset.Kind.IMAGE, "assets/invalid.png", "Invalid")));
        // The invalid image safely stops the old implementation before dangerous geometry is evaluated.
        var file = new AnimationFile(animation, Map.of("invalid", new byte[]{0}));
        var error = assertThrows(AutomationException.class, () -> FrameRenderer.render(file, 0, 32));
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, error.category());
    }
}
