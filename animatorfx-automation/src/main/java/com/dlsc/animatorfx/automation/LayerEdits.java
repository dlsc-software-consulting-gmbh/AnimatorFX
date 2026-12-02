package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.AudioLayer;
import com.dlsc.animatorfx.model.Easing;
import com.dlsc.animatorfx.model.Keyframe;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.LayerProperties;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.VideoLayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

/** Pure edits shared by the editor and automation clients. */
public final class LayerEdits {

    private LayerEdits() {
    }

    public static Animation updateLayer(Animation animation, String id, UnaryOperator<Layer> edit) {
        Objects.requireNonNull(edit, "edit");
        return Layers.replace(animation, id, layer -> {
            Layer result = edit.apply(layer);
            if (result instanceof AudioLayer audio) {
                Animatable<Double> volume = limited(audio.volume(), 0, 1, 1);
                Animatable<Double> balance = limited(audio.balance(), -1, 1, 0);
                double offset = Double.isFinite(audio.clipOffset()) ? Math.max(0, audio.clipOffset()) : 0;
                if (volume != audio.volume() || balance != audio.balance() || offset != audio.clipOffset()) {
                    result = audio.withVolume(volume).withBalance(balance).withClipOffset(offset);
                }
            } else if (result instanceof VideoLayer video) {
                double offset = Double.isFinite(video.clipOffset()) ? Math.max(0, video.clipOffset()) : 0;
                double width = video.width() > 0 && Double.isFinite(video.width()) ? video.width() : 1;
                double height = video.height() > 0 && Double.isFinite(video.height()) ? video.height() : 1;
                result = video.withClipOffset(offset).withWidth(width).withHeight(height)
                        .withVolume(limited(video.volume(), 0, 1, 1));
            }
            return layer.equals(result) ? layer : result;
        });
    }

    public static Animation setProperty(Animation animation, String id, String key, Animatable<?> value) {
        Objects.requireNonNull(value, "value");
        return updateLayer(animation, id, layer -> LayerProperties.set(layer, key, value));
    }

    public static Animation setValueAt(Animation animation, String id, String key, double time,
                                       Object value, boolean autoKey) {
        Objects.requireNonNull(value, "value");
        double at = Double.isFinite(time) ? Math.max(0, time) : 0;
        return updateLayer(animation, id, layer -> LayerProperties.set(layer, key,
                valueAt(LayerProperties.get(layer, key), at, value, autoKey)));
    }

    @SuppressWarnings("unchecked")
    private static <T> Animatable<T> valueAt(Animatable<T> current, double time, Object value, boolean autoKey) {
        T typed = (T) value;
        if (!autoKey && !current.isAnimated()) {
            return Animatable.of(typed);
        }
        Easing easing = Easing.LINEAR;
        for (Keyframe<T> keyframe : current.keyframes()) {
            if (Math.abs(keyframe.time() - time) < Animatable.TIME_EPSILON) {
                easing = keyframe.easing();
            }
        }
        return current.withKeyframe(time, typed, easing);
    }

    private static Animatable<Double> limited(Animatable<Double> value, double min, double max, double fallback) {
        boolean valid = value.isAnimated()
                ? value.keyframes().stream().allMatch(k -> k.value() >= min && k.value() <= max)
                : value.at(0) >= min && value.at(0) <= max;
        if (valid) {
            return value;
        }
        UnaryOperator<Double> clamp = v -> Double.isNaN(v) ? fallback : Math.clamp(v, min, max);
        if (!value.isAnimated()) {
            return Animatable.of(clamp.apply(value.at(0)));
        }
        List<Keyframe<Double>> keys = new ArrayList<>();
        for (Keyframe<Double> key : value.keyframes()) {
            keys.add(new Keyframe<>(key.id(), key.time(), clamp.apply(key.value()), key.easing()));
        }
        return Animatable.keyframed(keys);
    }
}
