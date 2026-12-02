package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Marker;
import com.dlsc.animatorfx.model.StateMachine;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** Pure marker operations shared by the editor and automation tools. */
public final class MarkerOperations {

    public static final double DEFAULT_LENGTH = 0.5;

    public static String nextName(Animation animation) {
        for (int i = 1; ; i++) {
            String name = "marker" + i;
            if (animation.marker(name).isEmpty()) return name;
        }
    }

    public static Optional<String> nameError(Animation animation, String name, String currentNameOrNull) {
        if (name == null || name.isBlank()) return Optional.of("A marker needs a name");
        if (!name.equals(currentNameOrNull) && animation.marker(name).isPresent()) {
            return Optional.of("There is already a marker named " + name);
        }
        return Optional.empty();
    }

    public static Marker limited(Marker marker, double duration, double frameRate) {
        double minLength = Math.min(TimelineMath.frame(frameRate), Math.max(duration, 0));
        double start = Math.clamp(Math.min(marker.start(), marker.end()), 0, Math.max(0, duration - minLength));
        double end = Math.clamp(Math.max(marker.start(), marker.end()), start + minLength,
                Math.max(duration, start + minLength));
        return new Marker(marker.name(), start, end);
    }

    public static Animation add(Animation animation, double time) {
        double start = Math.clamp(time, 0, Math.max(0, animation.duration() - DEFAULT_LENGTH));
        return create(animation, nextName(animation), start, start + DEFAULT_LENGTH);
    }

    public static Animation create(Animation animation, String name, double start, double end) {
        if (nameError(animation, name, null).isPresent()) {
            throw new IllegalArgumentException(nameError(animation, name, null).orElseThrow());
        }
        requireFiniteRange(start, end);
        List<Marker> markers = new ArrayList<>(animation.markers());
        markers.add(limited(new Marker(name, start, end), animation.duration(), animation.frameRate()));
        return animation.withMarkers(markers);
    }

    public static Animation update(Animation animation, String name, String newName, Double start, Double end) {
        Marker old = animation.marker(name).orElseThrow(() -> new IllegalArgumentException("Unknown marker"));
        String updatedName = newName == null ? old.name() : newName;
        if (nameError(animation, updatedName, name).isPresent()) {
            throw new IllegalArgumentException(nameError(animation, updatedName, name).orElseThrow());
        }
        double updatedStart = start == null ? old.start() : start;
        double updatedEnd = end == null ? old.end() : end;
        requireFiniteRange(updatedStart, updatedEnd);
        Marker updated = limited(new Marker(updatedName, updatedStart, updatedEnd),
                animation.duration(), animation.frameRate());
        Animation renamed = replace(animation, name, ignored -> updated);
        if (name.equals(updatedName)) return renamed;
        List<StateMachine> machines = animation.stateMachines().stream()
                .map(machine -> new StateMachine(machine.name(), machine.initialState(),
                        machine.states().stream().map(state -> state.marker().equals(name)
                                ? new StateMachine.State(state.name(), updatedName, state.loop(), state.x(), state.y())
                                : state).toList(), machine.transitions()))
                .toList();
        return renamed.withStateMachines(machines);
    }

    /** Strict removal for automation tools; referenced markers cannot be deleted. */
    public static Animation delete(Animation animation, String name) {
        if (animation.marker(name).isEmpty()) throw new IllegalArgumentException("Unknown marker");
        if (animation.stateMachines().stream().flatMap(machine -> machine.states().stream())
                .anyMatch(state -> state.marker().equals(name))) {
            throw new IllegalArgumentException("A marker used by a state cannot be deleted");
        }
        return remove(animation, name);
    }

    /** Removal used by the existing editor command API; unknown markers remain a no-op. */
    public static Animation remove(Animation animation, String name) {
        if (animation.stateMachines().stream().flatMap(machine -> machine.states().stream())
                .anyMatch(state -> state.marker().equals(name))) return animation;
        List<Marker> markers = new ArrayList<>(animation.markers());
        return markers.removeIf(marker -> marker.name().equals(name)) ? animation.withMarkers(markers) : animation;
    }

    public static Animation setRange(Animation animation, String name, double start, double end) {
        Marker marker = animation.marker(name).orElse(null);
        if (marker == null) return animation;
        requireFiniteRange(start, end);
        return replace(animation, name,
                current -> limited(new Marker(current.name(), start, end), animation.duration(), animation.frameRate()));
    }

    private static Animation replace(Animation animation, String name, UnaryOperator<Marker> update) {
        List<Marker> markers = new ArrayList<>(animation.markers());
        for (int i = 0; i < markers.size(); i++) {
            if (markers.get(i).name().equals(name)) {
                markers.set(i, update.apply(markers.get(i)));
                return animation.withMarkers(markers);
            }
        }
        return animation;
    }

    private static void requireFiniteRange(double start, double end) {
        if (!Double.isFinite(start) || !Double.isFinite(end)) {
            throw new IllegalArgumentException("Marker range must be finite");
        }
    }

    private MarkerOperations() {
    }
}
