package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.GroupLayer;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.LayerProperties;
import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.PathData;
import com.dlsc.animatorfx.model.ShapeLayer;
import com.dlsc.animatorfx.model.TextLayer;
import com.dlsc.animatorfx.model.io.AnimationJson;

/** Counts generated scene work before the evaluator or native graphics can allocate it. */
final class RenderBudget {

    private long remaining = 100_000;
    private int layers;
    private int effects;

    static void check(Animation animation) throws AutomationException {
        var budget = new RenderBudget();
        for (Layer layer : animation.layers()) budget.layer(layer, 1);
    }

    private void layer(Layer layer, int depth) throws AutomationException {
        if (++layers > 4096 || depth > AnimationJson.MAX_LAYER_DEPTH
                || layer.base().effects().size() > 64 - effects) throw limit();
        effects += layer.base().effects().size();
        take(1);
        if (layer instanceof ShapeLayer shape) {
            switch (shape.geometry()) {
                case Geometry.Polygon polygon -> take(polygon.sides());
                case Geometry.Star star -> take(2L * star.points());
                default -> take(8);
            }
            if (shape.stroke() != null) take(shape.stroke().dashArray().size());
        } else if (layer instanceof TextLayer text) {
            take(text.text().length());
            if (text.stroke() != null) take(text.stroke().dashArray().size());
        }
        if (layer.base().motionPath() != null) value(layer.base().motionPath().path());
        for (var property : LayerProperties.list(layer)) {
            if (property.value() instanceof Animatable.Static<?> fixed) {
                value(fixed.value());
            } else {
                var keys = property.value().keyframes();
                take(keys.size());
                for (var key : keys) value(key.value());
            }
        }
        if (layer instanceof GroupLayer group) {
            for (Layer child : group.children()) layer(child, depth + 1);
        }
    }

    private void value(Object value) throws AutomationException {
        take(1);
        if (value instanceof PathData path) {
            take(path.contours().size());
            for (var contour : path.contours()) take(contour.vertices().size());
        } else if (value instanceof Paint.LinearGradient gradient) {
            take(gradient.stops().size());
        } else if (value instanceof Paint.RadialGradient gradient) {
            take(gradient.stops().size());
        }
    }

    private void take(long amount) throws AutomationException {
        if (amount < 0 || amount > remaining) throw limit();
        remaining -= amount;
    }

    private static AutomationException limit() {
        return new AutomationException(AutomationException.Category.RESOURCE_LIMIT,
                "Rendering exceeds the scene complexity limit");
    }
}
