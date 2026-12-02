package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Easing;
import com.dlsc.animatorfx.model.Keyframe;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.LayerProperties;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Pure keyframe algorithms shared with editor commands. */
public final class KeyframeOperations {
    public record Ref(String layerId, String propertyKey, String keyframeId) {
    }

    public static Animation add(Animation animation, String layerId, String propertyKey, double time) {
        double at = Double.isFinite(time) ? Math.max(0, time) : 0;
        return LayerEdits.updateLayer(animation, layerId,
                layer -> LayerProperties.set(layer, propertyKey, sampled(LayerProperties.get(layer, propertyKey), at)));
    }

    public static Animation remove(Animation animation, Collection<Ref> refs) {
        return edit(animation, refs, (value, ids) -> {
            Animatable<?> result = value;
            for (String id : ids) result = result.withoutKeyframe(id);
            return result;
        });
    }

    public static Animation move(Animation animation, Collection<Ref> refs, double deltaSeconds) {
        return edit(animation, refs, (value, ids) -> moved(value, ids, deltaSeconds));
    }

    public static Animation easing(Animation animation, Collection<Ref> refs, Easing easing) {
        Objects.requireNonNull(easing, "easing");
        return edit(animation, refs, (value, ids) -> eased(value, ids, easing));
    }

    private interface Edit {
        Animatable<?> apply(Animatable<?> value, Set<String> ids);
    }

    private static Animation edit(Animation animation, Collection<Ref> refs, Edit edit) {
        Map<String, Map<String, Set<String>>> byLayer = new LinkedHashMap<>();
        for (Ref ref : refs) {
            byLayer.computeIfAbsent(ref.layerId(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(ref.propertyKey(), k -> new LinkedHashSet<>()).add(ref.keyframeId());
        }
        Animation after = animation;
        for (var entry : byLayer.entrySet()) {
            after = LayerEdits.updateLayer(after, entry.getKey(), layer -> {
                Layer result = layer;
                for (var property : entry.getValue().entrySet()) {
                    Animatable<?> value = LayerProperties.get(result, property.getKey());
                    result = LayerProperties.set(result, property.getKey(), edit.apply(value, property.getValue()));
                }
                return result;
            });
        }
        return after;
    }

    private static <T> Animatable<T> sampled(Animatable<T> current, double time) {
        for (Keyframe<T> key : current.keyframes()) {
            if (Math.abs(key.time() - time) < Animatable.TIME_EPSILON) return current;
        }
        return current.withKeyframe(time, current.at(time), Easing.LINEAR);
    }

    private static <T> Animatable<T> moved(Animatable<T> value, Set<String> ids, double delta) {
        if (!value.isAnimated() || !Double.isFinite(delta)) return value;
        List<Keyframe<T>> moved = new ArrayList<>();
        List<Keyframe<T>> unmoved = new ArrayList<>();
        for (Keyframe<T> key : value.keyframes()) {
            if (ids.contains(key.id())) {
                Keyframe<T> shifted = new Keyframe<>(key.id(), Math.max(0, key.time() + delta), key.value(), key.easing());
                moved.removeIf(other -> sameTime(other, shifted));
                moved.add(shifted);
            } else {
                unmoved.add(key);
            }
        }
        if (moved.isEmpty()) return value;
        unmoved.removeIf(key -> moved.stream().anyMatch(other -> sameTime(other, key)));
        unmoved.addAll(moved);
        return Animatable.keyframed(unmoved);
    }

    private static boolean sameTime(Keyframe<?> a, Keyframe<?> b) {
        return Math.abs(a.time() - b.time()) < Animatable.TIME_EPSILON;
    }

    private static <T> Animatable<T> eased(Animatable<T> value, Set<String> ids, Easing easing) {
        if (!value.isAnimated()) return value;
        List<Keyframe<T>> keys = new ArrayList<>();
        for (Keyframe<T> key : value.keyframes()) {
            keys.add(ids.contains(key.id()) ? new Keyframe<>(key.id(), key.time(), key.value(), easing) : key);
        }
        return Animatable.keyframed(keys);
    }

    private KeyframeOperations() {
    }
}
