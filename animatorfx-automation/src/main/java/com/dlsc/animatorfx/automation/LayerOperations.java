package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.AudioLayer;
import com.dlsc.animatorfx.model.GroupLayer;
import com.dlsc.animatorfx.model.Keyframe;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.LayerProperties;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.Mask;
import com.dlsc.animatorfx.model.MotionPath;
import com.dlsc.animatorfx.model.PathData;
import com.dlsc.animatorfx.model.PropertyRef;
import com.dlsc.animatorfx.model.SlotLayer;
import com.dlsc.animatorfx.model.Transform;
import com.dlsc.animatorfx.model.Vec2;
import com.dlsc.animatorfx.model.io.AnimationJson;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** Shared pure layer operations extracted from the editor; strict external validation belongs to DocumentEdits. */
public final class LayerOperations {

    public sealed interface Operation permits Create, Delete, Duplicate, Move, Reorder, Group, Ungroup, SetBase {
        List<String> ids();
    }

    public record Create(Layer layer, String parentId, int index) implements Operation {
        public Create {
            Objects.requireNonNull(layer, "layer");
        }

        @Override
        public List<String> ids() {
            return List.of(layer.id());
        }
    }

    public record Delete(List<String> ids) implements Operation {
        public Delete { ids = List.copyOf(ids); }
    }

    public record Duplicate(List<String> ids) implements Operation {
        public Duplicate { ids = List.copyOf(ids); }
    }

    public record Move(List<LayerMove> moves) implements Operation {
        public Move { moves = List.copyOf(moves); }

        @Override
        public List<String> ids() {
            return moves.stream().map(LayerMove::id).toList();
        }
    }

    public record Reorder(List<String> ids, Order order) implements Operation {
        public Reorder {
            ids = List.copyOf(ids);
            Objects.requireNonNull(order, "order");
        }
    }

    public record Group(List<String> ids, String groupId, String name) implements Operation {
        public Group {
            ids = List.copyOf(ids);
            Objects.requireNonNull(groupId, "groupId");
            Objects.requireNonNull(name, "name");
        }
    }

    public record Ungroup(List<String> ids) implements Operation {
        public Ungroup { ids = List.copyOf(ids); }
    }

    public record SetBase(String id, LayerBase base) implements Operation {
        public SetBase { Objects.requireNonNull(base, "base"); }

        @Override
        public List<String> ids() {
            return List.of(id);
        }
    }

    /** Strict staging boundary; the editor's permissive command factories use the pure methods below. */
    public static Animation apply(Animation before, Operation operation) throws AutomationException {
        Objects.requireNonNull(operation, "operation");
        List<String> ids = operation.ids();
        if (ids.isEmpty() || ids.size() > 2048 || ids.size() != new HashSet<>(ids).size()
                || ids.stream().anyMatch(id -> id == null)) {
            throw invalid("Provide distinct, nonempty layer IDs");
        }
        if (!(operation instanceof Create)) {
            for (String id : ids) {
                if (operation instanceof SetBase set && canUnlockTarget(before, set)) {
                    requireUnlockedAncestors(before, id);
                } else {
                    requireUnlocked(before, id);
                }
            }
        }
        Animation after;
        try {
            after = switch (operation) {
                case Create create -> {
                    if (Layers.find(before, create.layer().id()).isPresent()) throw invalid("Layer ID already exists");
                    if (create.parentId() != null) requireUnlocked(before, create.parentId());
                    yield addLayer(before, create.parentId(), create.index(), create.layer());
                }
                case Delete delete -> removeLayers(before, delete.ids());
                case Duplicate duplicate -> duplicateLayers(before, duplicate.ids());
                case Move move -> {
                    Animation placed = before;
                    for (LayerMove step : move.moves()) {
                        requireUnlocked(placed, step.id());
                        if (step.parentId() != null) requireUnlocked(placed, step.parentId());
                        placed = Layers.move(placed, step.id(), step.parentId(), step.index());
                    }
                    yield moveLayers(before, move.moves());
                }
                case Reorder reorder -> reorderLayers(before, reorder.ids(), reorder.order());
                case Group group -> {
                    if (group.groupId().isBlank() || Layers.find(before, group.groupId()).isPresent()) {
                        throw invalid("Group ID already exists or is empty");
                    }
                    Animation grouped = groupLayers(before, group.ids(), group.groupId(), group.name());
                    if (grouped == before) throw invalid("Grouping requires siblings and must keep masks together");
                    yield grouped;
                }
                case Ungroup ungroup -> {
                    for (String id : ungroup.ids()) {
                        if (!(Layers.find(before, id).orElseThrow() instanceof GroupLayer)) throw invalid("Not a group");
                    }
                    if (ungroupObstacle(before, ungroup.ids()).isPresent()) {
                        throw invalid("The group cannot be dissolved without changing its appearance");
                    }
                    yield ungroupLayers(before, ungroup.ids());
                }
                case SetBase set -> {
                    LayerBase base = set.base();
                    Layer existing = Layers.find(before, set.id()).orElseThrow(() -> invalid("Unknown layer: " + set.id()));
                    if (existing.base().locked() && !base.locked()
                            && !base.equals(existing.base().withLocked(false))) {
                        throw invalid("Unlocking may only change the target layer's locked flag");
                    }
                    if (!canUnlockTarget(before, set) && (!set.id().equals(base.id()) || !Double.isFinite(base.inPoint())
                            || !Double.isFinite(base.outPoint()) || base.inPoint() < 0
                            || base.outPoint() < base.inPoint() || base.outPoint() > before.duration())) {
                        throw invalid("Layer range must lie within the document and its ID cannot change");
                    }
                    yield LayerEdits.updateLayer(before, set.id(), layer -> layer.withBase(base));
                }
            };
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            throw invalid("Invalid layer parent, index or hierarchy: " + e.getMessage());
        }
        for (Layer layer : Layers.flatten(before)) {
            if (layer.base().locked() && !layer.equals(Layers.find(after, layer.id()).orElse(null))
                    && !(operation instanceof SetBase set && set.id().equals(layer.id())
                    && canUnlockTarget(before, set))) {
                throw invalid("The operation would modify a locked layer or descendant");
            }
        }
        if (nestingObstacle(after).isPresent()) throw invalid("Layer nesting limit exceeded");
        return after;
    }

    private static void requireUnlocked(Animation animation, String id) throws AutomationException {
        Layer layer = Layers.find(animation, id).orElseThrow(() -> invalid("Unknown layer: " + id));
        for (Layer current = layer; current != null;
             current = Layers.parentOf(animation, current.id()).orElse(null)) {
            if (current.base().locked()) throw invalid("Layer or ancestor is locked: " + current.id());
        }
    }

    private static void requireUnlockedAncestors(Animation animation, String id) throws AutomationException {
        Layer target = Layers.find(animation, id).orElseThrow(() -> invalid("Unknown layer: " + id));
        for (Layer parent = Layers.parentOf(animation, target.id()).orElse(null); parent != null;
             parent = Layers.parentOf(animation, parent.id()).orElse(null)) {
            if (parent.base().locked()) throw invalid("Layer ancestor is locked: " + parent.id());
        }
    }

    private static boolean canUnlockTarget(Animation animation, SetBase set) {
        Layer layer = Layers.find(animation, set.id()).orElse(null);
        return layer != null && layer.base().locked() && !set.base().locked()
                && set.base().equals(layer.base().withLocked(false));
    }

    private static AutomationException invalid(String message) {
        return new AutomationException(AutomationException.Category.INVALID_INPUT, message);
    }

    public static Animation addLayer(Animation a, String parentIdOrNull, int index, Layer layer) {
        Objects.requireNonNull(layer, "layer");
        return Layers.insert(a, parentIdOrNull, index, layer);
    }

    public static Animation removeLayers(Animation before, Collection<String> ids) {
        List<String> copy = List.copyOf(ids);
        Animation after = before;
        for (String id : copy) {
            after = Layers.remove(after, id);
        }
        if (after == before) {
            return before;
        }
        Set<String> removed = layerIds(before);
        removed.removeAll(layerIds(after));
        return after.withLayers(mapLayers(after.layers(), layer -> {
            Mask mask = layer.base().mask();
            return mask != null && removed.contains(mask.layerId())
                    ? layer.withBase(layer.base().withMask(null)) : layer;
        }));
    }

    public static Animation duplicateLayers(Animation before, Collection<String> ids) {
        Set<String> wanted = new LinkedHashSet<>(ids);
        List<Layer> originals = new ArrayList<>();
        collectTopMost(before.layers(), wanted, originals);
        Map<String, String> newIds = new HashMap<>();
        for (Layer original : originals) {
            for (Layer layer : subtree(original)) {
                newIds.put(layer.id(), UUID.randomUUID().toString());
            }
        }
        Animation after = before;
        Set<String> slotNames = slotNames(before);
        for (Layer original : originals) {
            Layer copy = translated(uniqueSlots(copy(original, newIds), slotNames), new Vec2(10, 10));
            copy = copy.withBase(copy.base().withName(original.name() + " copy"));
            String parentId = Layers.parentOf(after, original.id()).map(Layer::id).orElse(null);
            List<Layer> siblings = parentId == null ? after.layers()
                    : ((GroupLayer) Layers.find(after, parentId).orElseThrow()).children();
            after = Layers.insert(after, parentId, indexOf(siblings, original.id()) + 1, copy);
        }
        return after;
    }

    public static Animation moveLayer(Animation before, String id, String newParentIdOrNull, int index) {
        return move(before, List.of(new LayerMove(id, newParentIdOrNull, index)));
    }

    public static Animation moveLayers(Animation before, List<LayerMove> moves) {
        List<LayerMove> copy = List.copyOf(moves);
        return move(before, copy);
    }

    public static Animation addLayers(Animation before, String name, String parentIdOrNull, int index, List<Layer> layers) {
        List<Layer> copy = List.copyOf(layers);
        Animation after = before;
        for (int i = 0; i < copy.size(); i++) {
            after = Layers.insert(after, parentIdOrNull, index + i, copy.get(i));
        }
        return after;
    }

    public static Animation reorderLayers(Animation before, Collection<String> ids, Order order) {
        Set<String> wanted = Set.copyOf(ids);
        Objects.requireNonNull(order, "order");
        List<Layer> layers = reorder(before.layers(), wanted, order);
        return layers == before.layers() ? before : before.withLayers(layers);
    }

    public static Animation groupLayers(Animation before, Collection<String> ids, String groupId, String groupName) {
        Set<String> wanted = Set.copyOf(ids);
        Objects.requireNonNull(groupId, "groupId");
        Objects.requireNonNull(groupName, "groupName");
        if (wanted.isEmpty()) {
            return before;
        }
        String first = wanted.iterator().next();
        if (Layers.find(before, first).isEmpty()) {
            return before;
        }
        String parentId = Layers.parentOf(before, first).map(Layer::id).orElse(null);
        List<Layer> siblings = childrenOf(before, parentId);
        List<Layer> members = siblings.stream().filter(l -> wanted.contains(l.id())).toList();
        if (members.size() != wanted.size()) {
            return before;
        }
        for (Layer sibling : siblings) {
            Mask mask = sibling.base().mask();
            if (mask != null && wanted.contains(sibling.id()) != wanted.contains(mask.layerId())
                    && siblings.stream().anyMatch(l -> l.id().equals(mask.layerId()))) {
                return before;
            }
        }
        int top = indexOf(siblings, members.get(members.size() - 1).id());
        GroupLayer group = new GroupLayer(LayerBase.create(groupName, before.duration()).withId(groupId), members);
        Animation after = before;
        for (Layer member : members) {
            after = Layers.remove(after, member.id());
        }
        return Layers.insert(after, parentId, top - (members.size() - 1), group);
    }

    public static Animation ungroupLayers(Animation before, Collection<String> groupIds) {
        List<String> copy = List.copyOf(groupIds);
        Animation after = before;
        Set<String> dissolved = new HashSet<>();
        for (String id : copy) {
            if (!(Layers.find(after, id).orElse(null) instanceof GroupLayer group) || obstacle(group) != null) {
                continue;
            }
            String parentId = Layers.parentOf(after, id).map(Layer::id).orElse(null);
            int index = indexOf(childrenOf(after, parentId), id);
            after = Layers.remove(after, id);
            for (Layer child : group.children()) {
                after = Layers.insert(after, parentId, index++, baked(group, child));
            }
            dissolved.add(id);
        }
        if (dissolved.isEmpty()) {
            return before;
        }
        return after.withLayers(mapLayers(after.layers(), layer -> {
            Mask mask = layer.base().mask();
            return mask != null && dissolved.contains(mask.layerId())
                    ? layer.withBase(layer.base().withMask(null)) : layer;
        }));
    }

    public static Optional<String> nestingObstacle(Animation animation) {
        return exceeds(animation.layers(), AnimationJson.MAX_LAYER_DEPTH)
                ? Optional.of("Layers cannot be nested deeper than " + AnimationJson.MAX_LAYER_DEPTH + " levels.")
                : Optional.empty();
    }

    public static Set<String> slotNames(Animation animation) {
        Set<String> names = new HashSet<>();
        for (SlotLayer slot : Layers.slots(animation)) {
            names.add(slot.slotName());
        }
        return names;
    }

    public static String nextSlotName(Set<String> used) {
        int number = 1;
        while (used.contains("slot" + number)) {
            number++;
        }
        return "slot" + number;
    }

    public static Layer uniqueSlots(Layer layer, Set<String> used) {
        if (layer instanceof SlotLayer slot) {
            SlotLayer unique = used.contains(slot.slotName()) ? slot.withSlotName(nextSlotName(used)) : slot;
            used.add(unique.slotName());
            return unique;
        }
        if (layer instanceof GroupLayer group) {
            List<Layer> children = new ArrayList<>();
            for (Layer child : group.children()) {
                children.add(uniqueSlots(child, used));
            }
            return group.withChildren(children);
        }
        return layer;
    }

    public static boolean canMask(Animation animation, String id, String maskLayerId) {
        if (!areSiblings(animation, id, maskLayerId)
                || Layers.find(animation, id).orElse(null) instanceof AudioLayer
                || Layers.find(animation, maskLayerId).orElse(null) instanceof AudioLayer) {
            return false;
        }
        Set<String> seen = new HashSet<>();
        String current = maskLayerId;
        while (current != null && seen.add(current)) {
            Mask mask = Layers.find(animation, current).map(layer -> layer.base().mask()).orElse(null);
            current = mask == null ? null : mask.layerId();
            if (id.equals(current)) {
                return false;
            }
        }
        return true;
    }

    public static Optional<String> ungroupObstacle(Animation animation, Collection<String> groupIds) {
        for (String id : groupIds) {
            if (Layers.find(animation, id).orElse(null) instanceof GroupLayer group) {
                String obstacle = obstacle(group);
                if (obstacle != null) {
                    return Optional.of("Cannot ungroup \u201c" + group.name() + "\u201d: " + obstacle + ".");
                }
            }
        }
        return Optional.empty();
    }

    public static List<Layer> freshCopies(List<Layer> layers) {
        Map<String, String> newIds = new HashMap<>();
        for (Layer layer : layers) {
            for (Layer member : subtree(layer)) {
                newIds.put(member.id(), UUID.randomUUID().toString());
            }
        }
        Set<String> fresh = new HashSet<>(newIds.values());
        List<Layer> copies = new ArrayList<>();
        for (Layer layer : layers) {
            copies.add(copy(layer, newIds));
        }
        return mapLayers(copies, layer -> {
            Mask mask = layer.base().mask();
            return mask != null && !fresh.contains(mask.layerId())
                    ? layer.withBase(layer.base().withMask(null)) : layer;
        });
    }

    public static Layer translated(Layer layer, Vec2 delta) {
        if (layer instanceof AudioLayer) {
            return layer;
        }
        Transform transform = layer.base().transform();
        LayerBase base = layer.base().withTransform(
                transform.withPosition(mapValues(transform.position(), p -> p.plus(delta))));
        MotionPath motion = base.motionPath();
        if (motion != null) {
            List<PathData.Contour> contours = new ArrayList<>();
            for (PathData.Contour contour : motion.path().contours()) {
                contours.add(new PathData.Contour(contour.vertices().stream()
                        .map(v -> new PathData.Vertex(v.point().plus(delta), v.in(), v.out())).toList(), contour.closed()));
            }
            base = base.withMotionPath(motion.withPath(new PathData(contours)));
        }
        return layer.withBase(base);
    }

    private static boolean exceeds(List<Layer> layers, int levelsLeft) {
        if (layers.isEmpty()) {
            return false;
        }
        if (levelsLeft == 0) {
            return true;
        }
        for (Layer layer : layers) {
            if (layer instanceof GroupLayer group && exceeds(group.children(), levelsLeft - 1)) {
                return true;
            }
        }
        return false;
    }

    private static Animation move(Animation before, List<LayerMove> moves) {
        Animation moved = before;
        Set<String> ids = new HashSet<>();
        for (LayerMove move : moves) {
            if (Layers.find(moved, move.id()).isPresent()) {
                moved = Layers.move(moved, move.id(), move.parentId(), move.index());
                ids.add(move.id());
            }
        }
        if (ids.isEmpty()) {
            return before;
        }
        Animation placed = moved;
        Animation after = placed.withLayers(mapLayers(placed.layers(), layer -> {
            Mask mask = layer.base().mask();
            boolean concerned = mask != null && (ids.contains(layer.id()) || ids.contains(mask.layerId()));
            return concerned && !areSiblings(placed, layer.id(), mask.layerId())
                    ? layer.withBase(layer.base().withMask(null)) : layer;
        }));
        return after.layers().equals(before.layers()) ? before : after;
    }

    private static boolean areSiblings(Animation animation, String id, String otherId) {
        if (id.equals(otherId) || Layers.find(animation, id).isEmpty() || Layers.find(animation, otherId).isEmpty()) {
            return false;
        }
        return Objects.equals(Layers.parentOf(animation, id).map(Layer::id).orElse(null),
                Layers.parentOf(animation, otherId).map(Layer::id).orElse(null));
    }

    private static <T> Animatable<T> withFreshKeyframeIds(Animatable<T> value) {
        List<Keyframe<T>> list = new ArrayList<>();
        for (Keyframe<T> keyframe : value.keyframes()) {
            list.add(new Keyframe<>(UUID.randomUUID().toString(), keyframe.time(), keyframe.value(), keyframe.easing()));
        }
        return Animatable.keyframed(list);
    }

    private static Layer copy(Layer original, Map<String, String> newIds) {
        Layer copy = original;
        if (copy instanceof GroupLayer group) {
            List<Layer> children = new ArrayList<>();
            for (Layer child : group.children()) {
                children.add(copy(child, newIds));
            }
            copy = group.withChildren(children);
        }
        for (PropertyRef ref : LayerProperties.list(copy)) {
            if (ref.value().isAnimated()) {
                copy = LayerProperties.set(copy, ref.key(), withFreshKeyframeIds(ref.value()));
            }
        }
        LayerBase base = copy.base().withId(newIds.get(original.id())).withExportName("");
        Mask mask = base.mask();
        if (mask != null && newIds.containsKey(mask.layerId())) {
            base = base.withMask(new Mask(newIds.get(mask.layerId()), mask.mode()));
        }
        return copy.withBase(base);
    }

    private static void collectTopMost(List<Layer> layers, Set<String> wanted, List<Layer> out) {
        for (Layer layer : layers) {
            if (wanted.contains(layer.id())) {
                out.add(layer);
            } else if (layer instanceof GroupLayer group) {
                collectTopMost(group.children(), wanted, out);
            }
        }
    }

    private static List<Layer> subtree(Layer layer) {
        List<Layer> out = new ArrayList<>();
        out.add(layer);
        if (layer instanceof GroupLayer group) {
            for (Layer child : group.children()) {
                out.addAll(subtree(child));
            }
        }
        return out;
    }

    private static int indexOf(List<Layer> layers, String id) {
        for (int i = 0; i < layers.size(); i++) {
            if (layers.get(i).id().equals(id)) {
                return i;
            }
        }
        throw new IllegalStateException("Layer is not in its parent: " + id);
    }

    private static Set<String> layerIds(Animation animation) {
        Set<String> ids = new HashSet<>();
        for (Layer layer : Layers.flatten(animation)) {
            ids.add(layer.id());
        }
        return ids;
    }

    private static List<Layer> mapLayers(List<Layer> layers, UnaryOperator<Layer> fn) {
        List<Layer> out = new ArrayList<>(layers.size());
        boolean changed = false;
        for (Layer layer : layers) {
            Layer result = layer;
            if (result instanceof GroupLayer group) {
                List<Layer> children = mapLayers(group.children(), fn);
                if (children != group.children()) {
                    result = group.withChildren(children);
                }
            }
            result = fn.apply(result);
            changed |= result != layer;
            out.add(result);
        }
        return changed ? List.copyOf(out) : layers;
    }

    private static List<Layer> childrenOf(Animation animation, String parentIdOrNull) {
        return parentIdOrNull == null ? animation.layers()
                : ((GroupLayer) Layers.find(animation, parentIdOrNull).orElseThrow()).children();
    }

    private static <T> Animatable<T> mapValues(Animatable<T> value, UnaryOperator<T> fn) {
        if (!value.isAnimated()) {
            return Animatable.of(fn.apply(value.at(0)));
        }
        List<Keyframe<T>> list = new ArrayList<>();
        for (Keyframe<T> keyframe : value.keyframes()) {
            list.add(new Keyframe<>(keyframe.id(), keyframe.time(), fn.apply(keyframe.value()), keyframe.easing()));
        }
        return Animatable.keyframed(list);
    }

    private static List<Layer> reorder(List<Layer> layers, Set<String> wanted, Order order) {
        List<Layer> result = new ArrayList<>(layers.size());
        boolean changed = false;
        for (Layer layer : layers) {
            Layer mapped = layer;
            if (layer instanceof GroupLayer group) {
                List<Layer> children = reorder(group.children(), wanted, order);
                if (children != group.children()) {
                    mapped = group.withChildren(children);
                    changed = true;
                }
            }
            result.add(mapped);
        }
        Predicate<Layer> moves = layer -> wanted.contains(layer.id());
        List<Layer> ordered = new ArrayList<>(result);
        switch (order) {
            case FRONT -> {
                ordered.removeIf(moves);
                result.stream().filter(moves).forEach(ordered::add);
            }
            case BACK -> {
                ordered.removeIf(moves);
                ordered.addAll(0, result.stream().filter(moves).toList());
            }
            case FORWARD -> {
                for (int i = ordered.size() - 2; i >= 0; i--) {
                    if (moves.test(ordered.get(i)) && !moves.test(ordered.get(i + 1))) {
                        ordered.set(i, ordered.set(i + 1, ordered.get(i)));
                    }
                }
            }
            case BACKWARD -> {
                for (int i = 1; i < ordered.size(); i++) {
                    if (moves.test(ordered.get(i)) && !moves.test(ordered.get(i - 1))) {
                        ordered.set(i, ordered.set(i - 1, ordered.get(i)));
                    }
                }
            }
        }
        for (int i = 0; i < ordered.size() && !changed; i++) {
            changed = ordered.get(i) != layers.get(i);
        }
        return changed ? List.copyOf(ordered) : layers;
    }

    private static String obstacle(GroupLayer group) {
        LayerBase base = base(group);
        if (base.mask() != null || !base.effects().isEmpty() || base.motionPath() != null) {
            return "it has a mask, effects or a motion path";
        }
        if (base.opacity().isAnimated()) {
            return "its opacity is animated";
        }
        if (isIdentity(base.transform())) {
            return null;
        }
        if (isAnimated(base.transform())) {
            return "its transform is animated";
        }
        for (Layer child : group.children()) {
            if (isAnimated(child.base().transform()) || child.base().motionPath() != null) {
                return "it is transformed and the layer \u201c" + child.name() + "\u201d is animated";
            }
        }
        return null;
    }

    private static LayerBase base(Layer layer) {
        return layer.base();
    }

    private static boolean isAnimated(Transform t) {
        return t.anchor().isAnimated() || t.position().isAnimated() || t.scale().isAnimated()
                || t.rotation().isAnimated() || t.skew().isAnimated();
    }

    private static boolean isIdentity(Transform t) {
        return !isAnimated(t) && AffineMatrices.isIdentity(t.matrixAt(0));
    }

    private static Layer baked(GroupLayer group, Layer child) {
        LayerBase base = child.base();
        LayerBase groupBase = group.base();
        if (!isIdentity(groupBase.transform())) {
            Transform t = base.transform();
            AffineMatrices.Decomposed d = AffineMatrices.decompose(
                    AffineMatrices.multiply(groupBase.transform().matrixAt(0), t.matrixAt(0)), t.anchor().at(0));
            base = base.withTransform(new Transform(t.anchor(), Animatable.of(d.position()), Animatable.of(d.scale()),
                    Animatable.of(d.rotation()), Animatable.of(d.skew())));
        }
        double groupOpacity = groupBase.opacity().at(0);
        if (groupOpacity != 1) {
            base = base.withOpacity(mapValues(base.opacity(), o -> o * groupOpacity));
        }
        double in = Math.max(base.inPoint(), groupBase.inPoint());
        double out = Math.max(in, Math.min(base.outPoint(), groupBase.outPoint()));
        if (in != base.inPoint() || out != base.outPoint()) {
            base = base.withInPoint(in).withOutPoint(out);
        }
        return base == child.base() ? child : child.withBase(base);
    }

    public record LayerMove(String id, String parentId, int index) {
    }

    public enum Order {
        FORWARD("Bring Forward"), BACKWARD("Send Backward"), FRONT("Bring to Front"), BACK("Send to Back");

        private final String label;

        Order(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private LayerOperations() {
    }
}
