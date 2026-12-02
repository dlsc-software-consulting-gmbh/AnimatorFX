package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.PathData;
import com.dlsc.animatorfx.model.io.AnimationFile;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Objects;

/** Conservative bounds for native model structure and the asset bytes it references. */
public final class NativeModelBudget {
    public static final long MAX_MODEL_BYTES = 1024L * 1024;
    public static final long MAX_ASSET_BYTES = 32L * 1024 * 1024;
    public static final long MAX_TOTAL_BYTES = 128L * 1024 * 1024;
    public static final int MAX_DEPTH = 256;
    public static final int MAX_NODES = 100_000;
    public static final long MAX_EXPANDED_VERTICES = 16_384;

    private NativeModelBudget() {
    }

    /**
     * Measures without native JSON serialization or tree construction, rejecting over-budget
     * structures before candidate copying, writer allocation, or publication.
     */
    public static Accounting check(AnimationFile file) throws AutomationException {
        Objects.requireNonNull(file, "file");
        Accounting model = check(file.animation());
        Map<String, Long> sizes = new java.util.LinkedHashMap<>();
        file.assets().forEach((id, bytes) -> sizes.put(id, bytes == null ? null : (long) bytes.length));
        return check(file.animation(), sizes, model);
    }

    /** Checks a model against asset sizes without copying or exposing source asset bytes. */
    public static Accounting check(Animation animation, Map<String, Long> assetSizes) throws AutomationException {
        return check(animation, assetSizes, check(animation));
    }

    private static Accounting check(Animation animation, Map<String, Long> assetSizes, Accounting model)
            throws AutomationException {
        long totalAssets = 0;
        var metadata = animation.assets();
        if (metadata.size() != assetSizes.size()) {
            throw invalid("Native asset metadata and content do not match");
        }
        java.util.HashSet<String> ids = new java.util.HashSet<>();
        for (Asset asset : metadata) {
            Long size = assetSizes.get(asset.id());
            if (!ids.add(asset.id()) || size == null || size < 0) {
                throw invalid("Native asset metadata and content do not match");
            }
            if (size > MAX_ASSET_BYTES) throw limited("An asset exceeds 32 MiB");
            totalAssets += size;
            if (totalAssets > MAX_TOTAL_BYTES) throw limited("Aggregate asset content exceeds 128 MiB");
        }
        long total = model.modelBytes() + totalAssets;
        if (total > MAX_TOTAL_BYTES) throw limited("Native document and assets exceed 128 MiB");
        return new Accounting(model.modelBytes(), totalAssets, total, model.nodes(), model.depth(),
                model.expandedVertices());
    }

    /** Checks model-only structure before bounded layer/value inspection or expensive operations. */
    public static Accounting check(Animation animation) throws AutomationException {
        Objects.requireNonNull(animation, "animation");
        Counter counter = new Counter();
        counter.visit(animation);
        if (counter.bytes > MAX_MODEL_BYTES) throw limited("Native document model exceeds 1 MiB");
        return new Accounting(counter.bytes, 0, counter.bytes, counter.nodes, counter.deepest,
                counter.expandedVertices);
    }

    public record Accounting(long modelBytes, long assetBytes, long totalBytes, int nodes, int depth,
                             long expandedVertices) {
    }

    private static final class Counter {
        private final ArrayDeque<Value> pending = new ArrayDeque<>();
        private long bytes;
        private int nodes;
        private int deepest;
        private long expandedVertices;

        private void visit(Object root) throws AutomationException {
            pending.push(new Value(root, 1));
            while (!pending.isEmpty()) {
                Value value = pending.pop();
                if (value.value() == null) {
                    add(4);
                    continue;
                }
                int depth = value.depth();
                deepest = Math.max(deepest, depth);
                if (depth > MAX_DEPTH) throw limited("Native document nesting exceeds 256 levels");
                if (++nodes > MAX_NODES) throw limited("Native document has too many structural values");
                Object item = value.value();
                if (item instanceof Geometry.Polygon polygon) {
                    addExpandedVertices(polygon.sides());
                } else if (item instanceof Geometry.Star star) {
                    addExpandedVertices((long) star.points() * 2);
                } else if (item instanceof PathData path) {
                    long vertices = path.contours().stream().mapToLong(contour -> contour.vertices().size()).sum();
                    addExpandedVertices(vertices);
                }
                if (item instanceof String text) {
                    add(8L + (long) text.length() * 3);
                } else if (item instanceof Number || item instanceof Boolean || item instanceof Enum<?>) {
                    add(16);
                } else if (item instanceof Iterable<?> values) {
                    add(8);
                    for (Object child : values) pending.push(new Value(child, depth + 1));
                } else if (item instanceof Map<?, ?> map) {
                    add(8);
                    for (var entry : map.entrySet()) {
                        pending.push(new Value(entry.getKey(), depth + 1));
                        pending.push(new Value(entry.getValue(), depth + 1));
                    }
                } else if (item.getClass().isRecord()) {
                    var components = item.getClass().getRecordComponents();
                    add(16L + components.length * 8L);
                    for (var component : components) {
                        add(8L + (long) component.getName().length() * 3);
                        try {
                            pending.push(new Value(component.getAccessor().invoke(item), depth + 1));
                        } catch (IllegalAccessException | InvocationTargetException e) {
                            throw new AutomationException(AutomationException.Category.INVALID_DOCUMENT,
                                    "Native model structure could not be inspected", null, e);
                        }
                    }
                } else {
                    throw invalid("Unsupported value in native document model");
                }
            }
        }

        private void add(long amount) throws AutomationException {
            bytes += amount;
            if (bytes > MAX_MODEL_BYTES) throw limited("Native document model exceeds 1 MiB");
        }

        private void addExpandedVertices(long amount) throws AutomationException {
            expandedVertices += amount;
            if (expandedVertices > MAX_EXPANDED_VERTICES) {
                throw limited("Procedural or path geometry exceeds 16,384 expanded vertices");
            }
        }

    }

    private record Value(Object value, int depth) {
    }

    private static AutomationException limited(String message) {
        return new AutomationException(AutomationException.Category.RESOURCE_LIMIT, message);
    }

    private static AutomationException invalid(String message) {
        return new AutomationException(AutomationException.Category.INVALID_DOCUMENT, message);
    }
}
