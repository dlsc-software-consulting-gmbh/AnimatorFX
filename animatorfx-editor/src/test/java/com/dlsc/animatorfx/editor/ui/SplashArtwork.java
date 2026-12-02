package com.dlsc.animatorfx.editor.ui;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Easing;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.Keyframe;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.PathData;
import com.dlsc.animatorfx.model.Rgba;
import com.dlsc.animatorfx.model.ShapeLayer;
import com.dlsc.animatorfx.model.Stroke;
import com.dlsc.animatorfx.model.Transform;
import com.dlsc.animatorfx.model.Trim;
import com.dlsc.animatorfx.model.Vec2;
import com.dlsc.animatorfx.model.io.AnimationFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Original vector artwork for the splash. Regenerate its editable .afx resource with
 * {@code ./mvnw -pl animatorfx-editor -Dtest=SplashArtworkTest -Danimatorfx.splash.write=true test}.
 */
final class SplashArtwork {

    private static final double DURATION = 6;
    private static final String CYAN = "#67E8F9";
    private static final String VIOLET = "#A78BFA";
    private static final Paint NONE = new Paint.None();

    private SplashArtwork() {
    }

    static AnimationFile create() {
        List<Layer> layers = new ArrayList<>();
        layers.add(halo("cyan-atmosphere", 90, -70, 400, "#0891B244"));
        layers.add(halo("violet-atmosphere", 340, -40, 370, "#7C3AED44"));
        for (int x = 40; x < 720; x += 32) {
            for (int y = 38; y < 270; y += 32) {
                layers.add(shape("grid-" + x + "-" + y, Transform.at(x, y),
                        new Geometry.Ellipse(Animatable.of(new Vec2(1.5, 1.5))), solid("#A5B4FC22"), null));
            }
        }

        Paint ribbon = new Paint.LinearGradient(new Vec2(185, 90), new Vec2(535, 225),
                List.of(stop(0, CYAN), stop(0.5, "#818CF8"), stop(1, "#E879F9")));
        Geometry infinity = infinity();
        for (int i = 3; i >= 1; i--) {
            layers.add(shape("ribbon-aura-" + i, Transform.IDENTITY, infinity, NONE,
                    stroke(ribbon, 8 + i * 10)).withBase(
                    base("ribbon-aura-" + i).withOpacity(Animatable.of(0.035))));
        }
        layers.add(shape("ribbon", Transform.IDENTITY, infinity, NONE, stroke(ribbon, 4)));
        layers.add(new ShapeLayer(base("travelling-light"), infinity, Animatable.of(NONE),
                stroke(solid("#ECFEFF"), 2),
                new Trim(Animatable.of(0.0), Animatable.of(0.13), linear(0, 1))));

        for (int i = 0; i < 2; i++) {
            String id = "orbit-" + i;
            Transform orbit = Transform.at(360, 165).withAnchor(Animatable.of(new Vec2(240, 66)))
                    .withRotation(Animatable.of(i == 0 ? -23.0 : 23.0));
            layers.add(shape(id, orbit, new Geometry.Ellipse(Animatable.of(new Vec2(480, 132))),
                    NONE, stroke(solid(i == 0 ? "#67E8F933" : "#C4B5FD33"), 1)));
        }

        Transform emblem = Transform.at(360, 165).withAnchor(Animatable.of(new Vec2(29, 29)))
                .withRotation(Animatable.of(45.0));
        Paint jewel = new Paint.LinearGradient(Vec2.ZERO, new Vec2(58, 58),
                List.of(stop(0, "#CFFAFE"), stop(0.45, "#67E8F9"), stop(1, "#8B5CF6")));
        layers.add(shape("keyframe-glow", emblem,
                new Geometry.Rect(Animatable.of(new Vec2(58, 58)), Animatable.of(12.0)), jewel, null)
                .withBase(base("keyframe-glow").withTransform(emblem)
                        .withOpacity(pulse(0.12, 0.3))));
        layers.add(shape("keyframe", emblem,
                new Geometry.Rect(Animatable.of(new Vec2(58, 58)), Animatable.of(9.0)),
                solid("#111A35"), stroke(jewel, 2)));
        PathData triangle = new PathData(List.of(new PathData.Contour(List.of(
                corner(353, 153), corner(353, 177), corner(374, 165)), true)));
        layers.add(shape("play", Transform.IDENTITY, new Geometry.PathGeometry(Animatable.of(triangle)),
                solid("#CFFAFE"), null));

        for (int i = 0; i < 5; i++) {
            String id = "satellite-" + i;
            List<Keyframe<Vec2>> positions = new ArrayList<>();
            for (int j = 0; j <= 96; j++) {
                double angle = 2 * Math.PI * (j / 96.0 + i / 5.0);
                positions.add(new Keyframe<>(id + "-" + j, DURATION * j / 96,
                        new Vec2(360 + 240 * Math.cos(angle),
                                165 + 90 * Math.sin(angle)), Easing.LINEAR));
            }
            double size = i == 0 ? 13 : 7;
            Transform satellite = Transform.IDENTITY.withPosition(Animatable.keyframed(positions))
                    .withAnchor(Animatable.of(new Vec2(size / 2, size / 2)))
                    .withRotation(Animatable.of(45.0));
            layers.add(shape(id, satellite,
                    new Geometry.Rect(Animatable.of(new Vec2(size, size)), Animatable.of(1.5)),
                    solid(i % 2 == 0 ? CYAN : VIOLET), null));
        }

        PathData line = new PathData(List.of(new PathData.Contour(
                List.of(corner(220, 270), corner(500, 270)), false)));
        Paint track = new Paint.LinearGradient(new Vec2(220, 270), new Vec2(500, 270),
                List.of(stop(0, "#67E8F900"), stop(0.5, "#A5B4FC88"), stop(1, "#C4B5FD00")));
        layers.add(shape("timeline", Transform.IDENTITY, new Geometry.PathGeometry(Animatable.of(line)),
                NONE, stroke(track, 1)));
        for (int i = 0; i < 5; i++) {
            Transform tick = Transform.at(280 + i * 40, 270)
                    .withAnchor(Animatable.of(new Vec2(2.5, 2.5))).withRotation(Animatable.of(45.0));
            layers.add(shape("timeline-key-" + i, tick,
                    new Geometry.Rect(Animatable.of(new Vec2(5, 5)), Animatable.of(0.5)),
                    solid(i == 2 ? CYAN : "#64748B"), null));
        }
        return new AnimationFile(Animation.create("AnimatorFX - Motion begins here", 720, 460, DURATION)
                .withLayers(layers), Map.of());
    }

    private static ShapeLayer halo(String id, double x, double y, double size, String color) {
        Paint glow = new Paint.RadialGradient(new Vec2(size / 2, size / 2), size / 2,
                List.of(stop(0, color), stop(1, color.substring(0, 7) + "00")));
        return shape(id, Transform.at(x, y), new Geometry.Ellipse(Animatable.of(new Vec2(size, size))),
                glow, null);
    }

    private static Geometry infinity() {
        List<PathData.Vertex> vertices = new ArrayList<>();
        double step = 2 * Math.PI / 32;
        for (int i = 0; i < 32; i++) {
            double t = i * step;
            Vec2 point = new Vec2(360 + 165 * Math.cos(t), 165 + 64 * Math.sin(2 * t));
            Vec2 tangent = new Vec2(-165 * Math.sin(t) * step / 3, 128 * Math.cos(2 * t) * step / 3);
            vertices.add(new PathData.Vertex(point, new Vec2(-tangent.x(), -tangent.y()), tangent));
        }
        return new Geometry.PathGeometry(Animatable.of(new PathData(
                List.of(new PathData.Contour(vertices, true)))));
    }

    private static ShapeLayer shape(String id, Transform transform, Geometry geometry, Paint fill, Stroke stroke) {
        return new ShapeLayer(base(id).withTransform(transform), geometry, Animatable.of(fill), stroke, null);
    }

    private static LayerBase base(String id) {
        return LayerBase.create(id, DURATION).withId(id);
    }

    private static Paint solid(String color) {
        return new Paint.Solid(Rgba.parse(color));
    }

    private static Paint.Stop stop(double offset, String color) {
        return new Paint.Stop(offset, Rgba.parse(color));
    }

    private static Stroke stroke(Paint paint, double width) {
        return new Stroke(Animatable.of(paint), Animatable.of(width), Stroke.Cap.ROUND,
                Stroke.Join.ROUND, 4, List.of(), Animatable.of(0.0));
    }

    private static PathData.Vertex corner(double x, double y) {
        return new PathData.Vertex(new Vec2(x, y), Vec2.ZERO, Vec2.ZERO);
    }

    private static Animatable<Double> linear(double from, double to) {
        return Animatable.keyframed(List.of(new Keyframe<>("start", 0, from, Easing.LINEAR),
                new Keyframe<>("end", DURATION, to, Easing.LINEAR)));
    }

    private static Animatable<Double> pulse(double from, double to) {
        Easing ease = new Easing.CubicBezier(0.42, 0, 0.58, 1);
        return Animatable.keyframed(List.of(new Keyframe<>("start", 0, from, ease),
                new Keyframe<>("middle", DURATION / 2, to, ease),
                new Keyframe<>("end", DURATION, from, ease)));
    }
}
