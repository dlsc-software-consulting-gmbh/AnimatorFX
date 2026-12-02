package com.dlsc.animatorfx.editor.timeline;

import com.dlsc.animatorfx.editor.doc.Command;
import com.dlsc.animatorfx.editor.doc.Commands;
import com.dlsc.animatorfx.automation.MarkerOperations;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Marker;
import java.util.Optional;

/**
 * The marker edits that the timeline and the Document tab share. Markers are addressed by
 * name, which is unique in a document.
 */
public final class Markers {

    /** The length of a new marker in seconds. */
    public static final double DEFAULT_LENGTH = MarkerOperations.DEFAULT_LENGTH;

    private Markers() {
    }

    /** {@code marker1}, {@code marker2}, …: the first one that is free. */
    public static String nextName(Animation animation) {
        return MarkerOperations.nextName(animation);
    }

    /**
     * Why a marker cannot have that name: empty, or taken by another marker.
     *
     * @param currentNameOrNull the present name of the marker being renamed, which stays allowed
     */
    public static Optional<String> nameError(Animation animation, String name, String currentNameOrNull) {
        return MarkerOperations.nameError(animation, name, currentNameOrNull);
    }

    /**
     * A marker range inside {@code 0..duration} that is at least one frame long (when the
     * duration has room for it) and starts before it ends.
     */
    public static Marker limited(Marker marker, double duration, double frameRate) {
        return MarkerOperations.limited(marker, duration, frameRate);
    }

    /** Adds a marker of the default length at the time, with the next free name. */
    public static Command add(double time) {
        return Commands.setDocument("Add Marker", a -> MarkerOperations.add(a, time));
    }

    public static Command remove(String name) {
        return Commands.setDocument("Delete Marker", a -> MarkerOperations.remove(a, name));
    }

    /** Renames a marker; does nothing when the new name is not allowed. */
    public static Command rename(String name, String newName) {
        return Commands.setDocument("Rename Marker", a -> {
            if (nameError(a, newName, name).isPresent() || a.marker(name).isEmpty()) {
                return a;
            }
            return MarkerOperations.update(a, name, newName, null, null);
        });
    }

    /** Sets the range of a marker, limited as in {@link #limited}. */
    public static Command setRange(String commandName, String name, double start, double end) {
        return Commands.setDocument(commandName, a -> MarkerOperations.setRange(a, name, start, end));
    }
}
