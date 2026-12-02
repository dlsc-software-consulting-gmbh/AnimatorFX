package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.AudioLayer;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.SoundCue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** Pure sound-cue operations shared by the editor and automation tools. */
public final class CueOperations {

    public static double snapped(Animation animation, double time, boolean free) {
        double snapped = free ? time : TimelineMath.snap(time, animation.frameRate());
        return Math.clamp(snapped, 0, Math.max(0, animation.duration()));
    }

    public static List<Asset> audioAssets(Animation animation) {
        return animation.assets().stream().filter(asset -> asset.kind() == Asset.Kind.AUDIO).toList();
    }

    public static boolean isAudioAsset(Animation animation, String assetId) {
        return animation.assets().stream()
                .anyMatch(asset -> asset.kind() == Asset.Kind.AUDIO && asset.id().equals(assetId));
    }

    public static Optional<String> defaultAsset(Animation animation, String lastUsedOrNull) {
        if (lastUsedOrNull != null && isAudioAsset(animation, lastUsedOrNull)) return Optional.of(lastUsedOrNull);
        if (!animation.cues().isEmpty()) return Optional.of(animation.cues().getLast().assetId());
        String fromLayer = null;
        for (Layer layer : Layers.flatten(animation)) {
            if (layer instanceof AudioLayer audio) fromLayer = audio.assetId();
        }
        if (fromLayer != null) return Optional.of(fromLayer);
        List<Asset> sounds = audioAssets(animation);
        return sounds.isEmpty() ? Optional.empty() : Optional.of(sounds.getLast().id());
    }

    public static Animation create(Animation animation, SoundCue cue) {
        if (cue == null || cue.id().isBlank() || animation.cues().stream().anyMatch(other -> other.id().equals(cue.id()))) {
            throw new IllegalArgumentException("A unique cue ID is required");
        }
        SoundCue valid = inRange(animation, cue);
        if (valid == null) throw new IllegalArgumentException("Cue needs an audio asset and finite time and volume");
        List<SoundCue> cues = new ArrayList<>(animation.cues());
        cues.add(valid);
        return animation.withCues(cues);
    }

    public static Animation add(Animation animation, String cueId, String name, String assetId, double time,
                                double volume, boolean muted) {
        if (animation.cues().stream().anyMatch(other -> other.id().equals(cueId))) return animation;
        SoundCue valid = inRange(animation, new SoundCue(cueId, name, time, assetId, volume, muted));
        if (valid == null) return animation;
        List<SoundCue> cues = new ArrayList<>(animation.cues());
        cues.add(valid);
        return animation.withCues(cues);
    }

    public static Animation update(Animation animation, String cueId, UnaryOperator<SoundCue> update) {
        SoundCue old = animation.cues().stream().filter(cue -> cue.id().equals(cueId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown cue"));
        SoundCue requested = update.apply(old);
        SoundCue valid = inRange(animation, requested);
        if (valid == null || (!valid.id().equals(old.id())
                && animation.cues().stream().anyMatch(cue -> cue.id().equals(valid.id())))) {
            throw new IllegalArgumentException("Invalid cue update");
        }
        List<SoundCue> cues = new ArrayList<>(animation.cues());
        cues.set(cues.indexOf(old), valid);
        return animation.withCues(cues);
    }

    public static Animation tryUpdate(Animation animation, String cueId, UnaryOperator<SoundCue> update) {
        SoundCue old = animation.cues().stream().filter(cue -> cue.id().equals(cueId)).findFirst().orElse(null);
        if (old == null) return animation;
        SoundCue requested = update.apply(old);
        SoundCue valid = inRange(animation, requested);
        if (valid == null || valid.equals(old) || (!valid.id().equals(old.id())
                && animation.cues().stream().anyMatch(cue -> cue.id().equals(valid.id())))) return animation;
        List<SoundCue> cues = new ArrayList<>(animation.cues());
        cues.set(cues.indexOf(old), valid);
        return animation.withCues(cues);
    }

    public static Animation update(Animation animation, String cueId, String name, String assetId, Double time,
                                   Double volume, Boolean muted) {
        return update(animation, cueId, cue -> new SoundCue(cue.id(),
                name == null ? cue.name() : name, time == null ? cue.time() : time,
                assetId == null ? cue.assetId() : assetId, volume == null ? cue.volume() : volume,
                muted == null ? cue.muted() : muted));
    }

    /** Strict deletion for automation tools. */
    public static Animation delete(Animation animation, Collection<String> cueIds) {
        if (cueIds == null || cueIds.isEmpty() || cueIds.size() != new HashSet<>(cueIds).size()) {
            throw new IllegalArgumentException("Provide distinct cue IDs");
        }
        if (cueIds.stream().anyMatch(id -> animation.cues().stream().noneMatch(cue -> cue.id().equals(id)))) {
            throw new IllegalArgumentException("Unknown cue");
        }
        return remove(animation, cueIds);
    }

    /** Moves cues together, preserving their relative times and the editor's frame snapping rule. */
    public static Animation move(Animation animation, Collection<String> cueIds, double delta, boolean free) {
        List<String> ids = List.copyOf(cueIds);
        List<SoundCue> moving = new ArrayList<>();
        for (String id : ids) {
            animation.cues().stream().filter(cue -> cue.id().equals(id)).findFirst().ifPresent(moving::add);
        }
        if (moving.isEmpty() || !Double.isFinite(delta)) return animation;
        double first = moving.getFirst().time();
        double shift = snapped(animation, first + delta, free) - first;
        double earliest = moving.stream().mapToDouble(SoundCue::time).min().orElse(0);
        double latest = moving.stream().mapToDouble(SoundCue::time).max().orElse(0);
        shift = Math.max(shift, -earliest);
        shift = Math.min(shift, Math.max(0, animation.duration() - latest));
        double by = shift;
        List<SoundCue> cues = new ArrayList<>();
        for (SoundCue cue : animation.cues()) {
            cues.add(ids.contains(cue.id()) ? cue.withTime(Math.clamp(cue.time() + by, 0,
                    Math.max(0, animation.duration()))) : cue);
        }
        return animation.withCues(cues);
    }

    /** Tolerant removal used by existing editor command APIs. */
    public static Animation remove(Animation animation, Collection<String> cueIds) {
        var ids = new HashSet<>(cueIds);
        List<SoundCue> cues = new ArrayList<>(animation.cues());
        return cues.removeIf(cue -> ids.contains(cue.id())) ? animation.withCues(cues) : animation;
    }

    private static SoundCue inRange(Animation animation, SoundCue cue) {
        if (cue == null || !Double.isFinite(cue.time()) || !Double.isFinite(cue.volume())
                || !isAudioAsset(animation, cue.assetId())) return null;
        double time = Math.clamp(cue.time(), 0, Math.max(0, animation.duration()));
        double volume = Math.clamp(cue.volume(), 0, 1);
        return time == cue.time() && volume == cue.volume() ? cue : cue.withTime(time).withVolume(volume);
    }

    private CueOperations() {
    }
}
