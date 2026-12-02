package com.dlsc.animatorfx.importer;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Effect;
import com.dlsc.animatorfx.model.GroupLayer;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.MotionPath;
import com.dlsc.animatorfx.model.io.AnimationFile;

import java.io.IOException;
import java.util.ArrayDeque;

/** Bounds generated Lottie keyframes and embedded asset expansion before conversion allocates JSON. */
final class LottieExportBudget {
    private static final long MAX_GENERATED_SAMPLES = 100_000;
    private static final long MAX_EMBEDDED_ASSET_BYTES = 32L * 1024 * 1024;

    static void check(AnimationFile file) throws IOException {
        long assetBytes = 0;
        for (byte[] bytes : file.assets().values()) {
            if (bytes.length > MAX_EMBEDDED_ASSET_BYTES - assetBytes) {
                throw limited("Lottie embedded assets exceed 32 MiB");
            }
            assetBytes += bytes.length;
        }

        Animation animation = file.animation();
        double frameRate = animation.frameRate() > 0 ? animation.frameRate() : 30;
        ArrayDeque<Node> pending = new ArrayDeque<>();
        for (Layer layer : animation.layers()) pending.add(new Node(layer, false, 0, 0));
        long generatedSamples = 0;
        while (!pending.isEmpty()) {
            Node node = pending.removeFirst();
            Layer layer = node.layer();
            var base = layer.base();
            boolean opacityAnimated = base.opacity().isAnimated();
            double opacityFirst = node.opacityAnimated() ? node.opacityFirst() : 0;
            double opacityLast = node.opacityAnimated() ? node.opacityLast() : 0;
            if (opacityAnimated) {
                double[] range = range(opacityFirst, opacityLast, base.opacity());
                if (node.opacityAnimated()) {
                    generatedSamples = add(generatedSamples, sampleCount(range[0], range[1], frameRate));
                    if (layer instanceof GroupLayer) {
                        generatedSamples = add(generatedSamples, sampleCount(range[0], range[1], frameRate));
                    }
                }
                opacityFirst = range[0];
                opacityLast = range[1];
            }
            if (base.motionPath() != null) {
                MotionPath motion = base.motionPath();
                if (motion.progress().keyframes().size() >= 2) {
                    double[] range = range(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, motion.progress());
                    if (motion.orientToPath()) range = range(range[0], range[1], base.transform().rotation());
                    generatedSamples = add(generatedSamples, sampleCount(range[0], range[1], frameRate));
                }
            }
            for (Effect effect : base.effects()) {
                if (effect instanceof Effect.DropShadow shadow
                        && (shadow.offsetX().isAnimated() || shadow.offsetY().isAnimated())) {
                    double[] range = range(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                            shadow.offsetX(), shadow.offsetY());
                    generatedSamples = add(generatedSamples, sampleCount(range[0], range[1], frameRate) * 2);
                }
            }
            if (generatedSamples > MAX_GENERATED_SAMPLES) {
                throw limited("Lottie per-frame expansion exceeds 100,000 generated samples");
            }
            if (layer instanceof GroupLayer group) {
                boolean inheritedAnimated = node.opacityAnimated() || opacityAnimated;
                for (Layer child : group.children()) {
                    pending.addLast(new Node(child, inheritedAnimated, opacityFirst, opacityLast));
                }
            }
        }
    }

    private static double[] range(double first, double last, Animatable<?>... values) throws IOException {
        for (Animatable<?> value : values) {
            if (!value.isAnimated()) continue;
            for (var keyframe : value.keyframes()) {
                double time = keyframe.time();
                if (!Double.isFinite(time)) throw limited("Lottie keyframe time is not finite");
                first = Math.min(first, time);
                last = Math.max(last, time);
            }
        }
        if (first == Double.POSITIVE_INFINITY || last == Double.NEGATIVE_INFINITY) {
            throw limited("Lottie expansion has no finite keyframe range");
        }
        return new double[]{first, last};
    }

    private static long sampleCount(double from, double to, double frameRate) throws IOException {
        if (!Double.isFinite(from) || !Double.isFinite(to) || !Double.isFinite(frameRate) || frameRate <= 0) {
            throw limited("Lottie frame range is not finite");
        }
        double first = Math.floor(from * frameRate);
        double last = Math.max(first + 1, Math.ceil(to * frameRate));
        if (!Double.isFinite(first) || !Double.isFinite(last)
                || first <= Long.MIN_VALUE || last >= Long.MAX_VALUE) {
            throw limited("Lottie frame range exceeds numeric limits");
        }
        double samples = last - first + 1;
        if (!Double.isFinite(samples) || samples < 1 || samples > MAX_GENERATED_SAMPLES) {
            throw limited("Lottie per-frame expansion exceeds 100,000 generated samples");
        }
        return (long) samples;
    }

    private static long add(long current, long amount) throws IOException {
        if (amount < 0 || amount > MAX_GENERATED_SAMPLES - current) {
            throw limited("Lottie per-frame expansion exceeds 100,000 generated samples");
        }
        return current + amount;
    }

    private static LottieExportLimitException limited(String message) {
        return new LottieExportLimitException(message);
    }

    private record Node(Layer layer, boolean opacityAnimated, double opacityFirst, double opacityLast) {
    }

    private LottieExportBudget() {
    }
}
