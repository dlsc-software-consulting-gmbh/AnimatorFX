package com.dlsc.animatorfx.model.io;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.GroupLayer;
import com.dlsc.animatorfx.model.Keyframe;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.PropertyRef.ValueType;

import java.util.Map;

/**
 * Maps an {@link Animation} to and from the JSON tree of {@code animation.json} (see {@link Json}
 * for the tree's value types).
 */
public final class AnimationJson {

    /**
     * How deep layers may be nested in groups; a top-level layer is at depth 1. The limit keeps
     * the JSON text within the nesting that {@link Json} parses, and writing and reading within
     * the stack of any thread. A document nested deeper cannot be written.
     */
    public static final int MAX_LAYER_DEPTH = 100;

    private AnimationJson() {
    }

    /**
     * The document as a JSON tree in the current format. Members that have their default value
     * are left out.
     */
    public static Map<String, Object> toJson(Animation animation) {
        return AnimationJsonWriter.document(animation);
    }

    /** A single property value in the same representation used by the native document writer. */
    public static Object valueToJson(ValueType type, Object value) {
        return AnimationJsonWriter.value(type, value);
    }

    /** A keyframe in the native format, including its stable ID and optional easing. */
    public static Map<String, Object> keyframeToJson(ValueType type, Keyframe<?> keyframe) {
        return AnimationJsonWriter.keyframe(keyframe, value -> AnimationJsonWriter.value(type, value));
    }

    /**
     * Native layer details without recursively encoding group children.
     * Callers can enumerate children separately.
     */
    public static Map<String, Object> layerToJson(Layer layer, double duration) {
        Layer bounded = layer instanceof GroupLayer group ? group.withChildren(java.util.List.of()) : layer;
        Map<String, Object> result = AnimationJsonWriter.layerDetails(bounded, duration);
        if (layer instanceof GroupLayer) result.remove("children");
        return result;
    }

    /**
     * Reads one static property value using the native document reader. Document-level constraints
     * such as keyframe topology and asset references still require validating the resulting document.
     */
    public static Object valueFromJson(ValueType type, Object json) throws AnimationFormatException {
        Node node = Node.root(json);
        try {
            return new AnimationJsonReader().value(type, node);
        } catch (IllegalArgumentException | NullPointerException | ClassCastException e) {
            throw node.error("Invalid property value: " + e.getMessage(), e);
        }
    }

    /**
     * Reads a document from a JSON tree, migrating older format versions. Missing optional members
     * take their defaults and unknown members are ignored.
     *
     * @throws AnimationFormatException if the tree is not a valid document; it carries the path of
     *                                  the offending element
     */
    public static Animation fromJson(Object json) throws AnimationFormatException {
        Node root = Node.root(json);
        Node version = root.required("formatVersion");
        int from = version.integer();
        if (from > Animation.CURRENT_FORMAT) {
            throw version.error("Format version " + from + " is newer than the supported version "
                    + Animation.CURRENT_FORMAT);
        }
        if (from < 1) {
            throw version.error("Format version must be at least 1 but is " + from);
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> current = migrate((Map<String, Object>) json, from);
        Node document = Node.root(current);
        try {
            return new AnimationJsonReader().document(document);
        } catch (IllegalArgumentException | NullPointerException | ClassCastException e) {
            // The reader validates before it builds; this only guards against a check it lacks.
            throw document.error("Invalid document: " + e.getMessage(), e);
        }
    }

    /**
     * Brings a document tree of an older format version to {@link Animation#CURRENT_FORMAT}.
     */
    static Map<String, Object> migrate(Map<String, Object> json, int fromVersion) {
        // Versions 2 (audio), 3 (video), and 4 (state machines) add optional members.
        return json;
    }
}
