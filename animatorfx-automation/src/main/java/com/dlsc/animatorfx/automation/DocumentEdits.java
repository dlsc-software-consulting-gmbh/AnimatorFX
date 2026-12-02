package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.AudioLayer;
import com.dlsc.animatorfx.model.Easing;
import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Effect;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.ImageLayer;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.LayerProperties;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.Mask;
import com.dlsc.animatorfx.model.MotionPath;
import com.dlsc.animatorfx.model.PropertyRef;
import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.PathData;
import com.dlsc.animatorfx.model.Rgba;
import com.dlsc.animatorfx.model.SoundCue;
import com.dlsc.animatorfx.model.SlotLayer;
import com.dlsc.animatorfx.model.ShapeLayer;
import com.dlsc.animatorfx.model.StateMachine;
import com.dlsc.animatorfx.model.Stroke;
import com.dlsc.animatorfx.model.TextLayer;
import com.dlsc.animatorfx.model.Trim;
import com.dlsc.animatorfx.model.Vec2;
import com.dlsc.animatorfx.model.VideoLayer;
import com.dlsc.animatorfx.model.io.AnimationFile;
import com.dlsc.animatorfx.model.io.AnimationFormatException;
import com.dlsc.animatorfx.model.io.AnimationIO;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/** Validates and stages edits without modifying their source. */
public final class DocumentEdits {

    public static final String REWRITE_WARNING = "Rewriting may discard unknown native document fields.";

    private DocumentEdits() {
    }

    public sealed interface Edit permits RenameLayer, SetValue, AddKeyframe, RemoveKeyframes, MoveKeyframes, SetEasing,
            SetGeometry, SetFill, SetStroke, SetText, SetTextPartial, SetImage, SetVideo, SetAudio, SetMask, AddEffect, UpdateEffect, MoveEffect, RemoveEffect,
            SetTrim, SetMotionPath, ConvertToPath, LayerChange, TimelineEdit, SetDocument, SetSlot {
        String id();
    }

    public record SetDocument(String name, Double width, Double height, Double duration,
                              Double frameRate, Rgba background) implements Edit {
        @Override
        public String id() {
            return null;
        }
    }

    public sealed interface TimelineEdit extends Edit permits CreateMarker, UpdateMarker, DeleteMarker, CreateCue,
            UpdateCue, DeleteCues, CreateMachine, UpdateMachine, DeleteMachine, CreateState, UpdateState,
            DeleteStates, CreateTransition, UpdateTransition, DeleteTransitions {
        @Override
        default String id() {
            return null;
        }
    }

    public record CreateMarker(String name, double start, double end) implements TimelineEdit {
    }

    public record UpdateMarker(String name, String newName, Double start, Double end) implements TimelineEdit {
    }

    public record DeleteMarker(String name) implements TimelineEdit {
    }

    public record CreateCue(SoundCue cue) implements TimelineEdit {
    }

    public record UpdateCue(String id, String name, String assetId, Double time, Double volume,
                            Boolean muted) implements TimelineEdit {
    }

    public record DeleteCues(List<String> ids) implements TimelineEdit {
        public DeleteCues {
            ids = List.copyOf(ids);
        }
    }

    public record CreateMachine(StateMachine machine) implements TimelineEdit {
    }

    public record UpdateMachine(String oldName, StateMachine machine) implements TimelineEdit {
    }

    public record DeleteMachine(String name) implements TimelineEdit {
    }

    public record CreateState(String machineName, StateMachine.State state, boolean initial) implements TimelineEdit {
    }

    public record UpdateState(String machineName, String oldName, String name, String marker, Boolean loop,
                              Double x, Double y, Boolean initial, boolean useInitial) implements TimelineEdit {
    }

    public record DeleteStates(String machineName, List<String> names) implements TimelineEdit {
        public DeleteStates {
            names = List.copyOf(names);
        }
    }

    public record CreateTransition(String machineName, StateMachine.Transition transition) implements TimelineEdit {
    }

    public record UpdateTransition(String machineName, StateMachine.Transition previous,
                                   StateMachine.Transition updated) implements TimelineEdit {
    }

    public record DeleteTransitions(String machineName, List<StateMachine.Transition> transitions)
            implements TimelineEdit {
        public DeleteTransitions {
            transitions = List.copyOf(transitions);
        }
    }

    public record LayerChange(LayerOperations.Operation operation) implements Edit {
        public LayerChange {
            Objects.requireNonNull(operation, "operation");
        }

        @Override
        public String id() {
            return operation.ids().isEmpty() ? null : operation.ids().getFirst();
        }
    }

    public record RenameLayer(String id, String name) implements Edit {
    }

    public record SetValue(String id, String property, double time, Object value, boolean autoKey) implements Edit {
    }

    public record SetGeometry(String id, Geometry geometry, double time, boolean autoKey) implements Edit {
    }

    public record SetFill(String id, Paint paint, double time, boolean autoKey) implements Edit {
    }

    public record SetStroke(String id, Stroke stroke, double time, boolean autoKey) implements Edit {
    }

    public record SetText(String id, String text, String fontFamily, String fontAssetId, double fontSize,
                          TextLayer.Weight fontWeight, boolean italic, TextLayer.Align alignment) implements Edit {
    }

    public record SetTextPartial(String id, String text, String fontFamily, boolean fontAssetSupplied,
                                 String fontAssetId, Double fontSize, TextLayer.Weight fontWeight,
                                 Boolean italic, TextLayer.Align alignment) implements Edit {
    }

    public record SetImage(String id, String assetId, Double width, Double height) implements Edit {
    }

    public record SetSlot(String id, String slotName, Double width, Double height) implements Edit {
    }

    public record SetVideo(String id, String assetId, Double width, Double height, Double clipOffset,
                           Boolean loop, Boolean muted) implements Edit {
    }

    public record SetAudio(String id, String assetId, Double clipOffset, Boolean loop, Boolean muted) implements Edit {
    }

    public record SetMask(String id, Mask mask) implements Edit {
    }

    public record AddEffect(String id, Effect effect) implements Edit {
    }

    public record UpdateEffect(String id, int index, Effect effect) implements Edit {
    }

    public record MoveEffect(String id, int from, int to) implements Edit {
    }

    public record RemoveEffect(String id, int index) implements Edit {
    }

    public record SetTrim(String id, Trim trim) implements Edit {
    }

    public record SetMotionPath(String id, MotionPath motionPath) implements Edit {
    }

    public record ConvertToPath(List<String> ids, double time) implements Edit {
        public ConvertToPath {
            ids = List.copyOf(ids);
        }

        @Override
        public String id() {
            return ids.isEmpty() ? null : ids.getFirst();
        }
    }

    public record AddKeyframe(String id, String property, double time) implements Edit {
    }

    public record RemoveKeyframes(String id, String property, List<String> keyframeIds) implements Edit {
        public RemoveKeyframes {
            keyframeIds = List.copyOf(keyframeIds);
        }
    }

    public record MoveKeyframes(String id, String property, List<String> keyframeIds, double deltaSeconds) implements Edit {
        public MoveKeyframes {
            keyframeIds = List.copyOf(keyframeIds);
        }
    }

    public record SetEasing(String id, String property, List<String> keyframeIds, Easing easing) implements Edit {
        public SetEasing {
            keyframeIds = List.copyOf(keyframeIds);
        }
    }

    public static final class Result {
        private final DocumentSnapshot base;
        private final AnimationFile file;
        private final List<String> changes;

        private Result(DocumentSnapshot base, AnimationFile file, List<String> changes) {
            this.base = base;
            this.file = DocumentSnapshot.copy(file);
            this.changes = List.copyOf(changes);
        }

        public DocumentSnapshot base() {
            return base;
        }

        public AnimationFile file() {
            return DocumentSnapshot.copy(file);
        }

        public List<String> changes() {
            return changes;
        }
    }

    public static Result apply(DocumentSnapshot base, List<Edit> edits) throws AutomationException {
        Objects.requireNonNull(base, "base");
        Candidate candidate = apply(base.file(), edits);
        return new Result(base, candidate.file(), candidate.changes());
    }

    public static final class Candidate {
        private final AnimationFile file;
        private final List<String> changes;

        private Candidate(AnimationFile file, List<String> changes) {
            this.file = DocumentSnapshot.copy(file);
            this.changes = List.copyOf(changes);
        }

        public AnimationFile file() {
            return DocumentSnapshot.copy(file);
        }

        public List<String> changes() {
            return changes;
        }
    }

    public static Candidate apply(AnimationFile input, List<Edit> edits) throws AutomationException {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(edits, "edits");
        NativeModelBudget.check(input);
        if (edits.size() > 1 && edits.stream().anyMatch(edit -> isUnlock(input.animation(), edit))) {
            throw invalid("Unlocking must be a separate target-only operation");
        }
        AnimationFile original = DocumentSnapshot.copy(input);
        Animation candidate = original.animation();
        List<String> changes = new ArrayList<>();
        for (Edit edit : edits) {
            if (edit instanceof SetDocument set) {
                if (set.name() == null && set.width() == null && set.height() == null
                        && set.duration() == null && set.frameRate() == null && set.background() == null) {
                    throw invalid("At least one document field must be provided");
                }
                if (set.name() != null && set.name().length() > 1024) throw invalid("Document name is too long");
                if (set.width() != null && (!Double.isFinite(set.width()) || set.width() < 1 || set.width() > 100_000)
                        || set.height() != null && (!Double.isFinite(set.height()) || set.height() < 1 || set.height() > 100_000)
                        || set.frameRate() != null && (!Double.isFinite(set.frameRate()) || set.frameRate() < 1 || set.frameRate() > 240)
                        || set.duration() != null && !Double.isFinite(set.duration())) {
                    throw invalid("Invalid document settings");
                }
                Animation before = candidate;
                if (set.name() != null) candidate = candidate.withName(set.name().strip());
                if (set.width() != null) candidate = candidate.withWidth(set.width());
                if (set.height() != null) candidate = candidate.withHeight(set.height());
                if (set.frameRate() != null) candidate = candidate.withFrameRate(set.frameRate());
                if (set.duration() != null) {
                    candidate = candidate.withDuration(Math.max(set.duration(), TimelineMath.frame(candidate.frameRate())));
                }
                if (set.background() != null) {
                    validateColor(set.background());
                    candidate = candidate.withBackground(set.background());
                }
                if (candidate.equals(before)) throw invalid("Document settings are unchanged");
                changes.add(documentDescription(before, candidate));
                continue;
            }
            if (edit instanceof LayerChange change) {
                Animation before = candidate;
                candidate = LayerOperations.apply(candidate, change.operation());
                if (candidate != before) {
                    changes.add(layerChangeDescription(before, candidate, change.operation()));
                }
                continue;
            }
            if (edit instanceof TimelineEdit timelineEdit) {
                Animation before = candidate;
                candidate = applyTimeline(candidate, timelineEdit);
                if (candidate != before) changes.add(timelineDescription(before, candidate, timelineEdit));
                continue;
            }
            if (edit == null || edit.id() == null) {
                throw invalid("An edit needs a layer id");
            }
            Layer layer = Layers.find(candidate, edit.id()).orElseThrow(() -> invalid("Unknown layer: " + edit.id()));
            for (Layer current = layer; current != null;
                 current = Layers.parentOf(candidate, current.id()).orElse(null)) {
                if (current.base().locked()) {
                    throw invalid("Layer is locked: " + current.id());
                }
            }
            Animation before = candidate;
            int changeStart = changes.size();
            switch (edit) {
                case LayerChange ignored -> throw new IllegalStateException("Layer changes are handled above");
                case TimelineEdit ignored -> throw new IllegalStateException("Timeline changes are handled above");
                case SetDocument ignored -> throw new IllegalStateException("Document changes are handled above");
                case RenameLayer rename -> {
                    if (rename.name() == null) {
                        throw invalid("A layer name must be a string");
                    }
                    candidate = LayerEdits.updateLayer(candidate, edit.id(),
                            l -> l.withBase(l.base().withName(rename.name())));
                    if (candidate != before) {
                        changes.add("Rename layer " + edit.id() + " to " + rename.name());
                    }
                }
                case SetValue set -> {
                    if (!Double.isFinite(set.time()) || set.time() < 0 || set.time() > candidate.duration() || set.property() == null) {
                        throw invalid("A property and a finite nonnegative time are required");
                    }
                    PropertyRef property = LayerProperties.list(layer).stream()
                            .filter(p -> p.key().equals(set.property())).findFirst()
                            .orElseThrow(() -> invalid("Unknown property: " + set.property()));
                    Object value = checkedValue(property, set.value());
                    candidate = LayerEdits.setValueAt(candidate, edit.id(), set.property(), set.time(), value, set.autoKey());
                    if (candidate != before) {
                        changes.add("Change " + set.property() + " on layer " + edit.id() + " at " + set.time());
                    }
                }
                case SetGeometry set -> {
                    if (!(layer instanceof ShapeLayer shape) || set.geometry() == null) {
                        throw invalid("Geometry can only be set on shape layers");
                    }
                    validTime(set.time(), candidate.duration());
                    validateGeometry(set.geometry());
                    candidate = LayerEdits.updateLayer(candidate, set.id(), current -> {
                        if (!(current instanceof ShapeLayer currentShape)) return current;
                        return currentShape.withGeometry(set.geometry());
                    });
                    changes.add("Set geometry on layer " + set.id());
                }
                case SetFill set -> {
                    if (set.paint() == null) throw invalid("A fill paint is required");
                    validatePaint(set.paint());
                    validTime(set.time(), candidate.duration());
                    property(layer, "fill");
                    candidate = LayerEdits.setValueAt(candidate, set.id(), "fill", set.time(), set.paint(), set.autoKey());
                    changes.add("Set fill on layer " + set.id());
                }
                case SetStroke set -> {
                    if (!(layer instanceof ShapeLayer) && !(layer instanceof TextLayer)) {
                        throw invalid("Stroke can only be set on shape or text layers");
                    }
                    if (set.stroke() != null) validateStroke(set.stroke());
                    candidate = LayerEdits.updateLayer(candidate, set.id(), current -> current instanceof ShapeLayer shape
                            ? shape.withStroke(set.stroke()) : ((TextLayer) current).withStroke(set.stroke()));
                    changes.add("Set stroke on layer " + set.id());
                }
                case SetText set -> {
                    if (!(layer instanceof TextLayer)) throw invalid("Text can only be set on text layers");
                    if (set.text() == null || set.fontFamily() == null || set.fontSize() <= 0
                            || !Double.isFinite(set.fontSize()) || set.fontWeight() == null || set.alignment() == null) {
                        throw invalid("Invalid text settings");
                    }
                    if (set.fontAssetId() != null) requireAsset(candidate, set.fontAssetId(), Asset.Kind.FONT);
                    candidate = LayerEdits.updateLayer(candidate, set.id(), current -> ((TextLayer) current)
                            .withText(set.text()).withFontFamily(set.fontFamily()).withFontAssetId(set.fontAssetId())
                            .withFontSize(Animatable.of(set.fontSize())).withFontWeight(set.fontWeight())
                            .withItalic(set.italic()).withAlignment(set.alignment()));
                    changes.add("Set text on layer " + set.id());
                }
                case SetTextPartial set -> {
                    if (!(layer instanceof TextLayer)) throw invalid("Text can only be set on text layers");
                    if (set.text() == null && set.fontFamily() == null && !set.fontAssetSupplied()
                            && set.fontSize() == null && set.fontWeight() == null && set.italic() == null
                            && set.alignment() == null) throw invalid("At least one text field must be provided");
                    if (set.fontSize() != null && (!Double.isFinite(set.fontSize()) || set.fontSize() <= 0)) {
                        throw invalid("Font size must be finite and greater than zero");
                    }
                    if (!set.fontAssetSupplied() && set.fontAssetId() != null) {
                        throw invalid("A font asset value must be explicitly supplied");
                    }
                    if (set.fontAssetSupplied() && set.fontAssetId() != null) {
                        requireAsset(candidate, set.fontAssetId(), Asset.Kind.FONT);
                    }
                    candidate = LayerEdits.updateLayer(candidate, set.id(), current -> {
                        TextLayer result = (TextLayer) current;
                        if (set.text() != null) result = result.withText(set.text());
                        if (set.fontFamily() != null) result = result.withFontFamily(set.fontFamily());
                        if (set.fontAssetSupplied()) result = result.withFontAssetId(set.fontAssetId());
                        if (set.fontSize() != null) result = result.withFontSize(Animatable.of(set.fontSize()));
                        if (set.fontWeight() != null) result = result.withFontWeight(set.fontWeight());
                        if (set.italic() != null) result = result.withItalic(set.italic());
                        if (set.alignment() != null) result = result.withAlignment(set.alignment());
                        return result;
                    });
                    changes.add("Set text on layer " + set.id());
                }
                case SetImage set -> {
                    if (!(layer instanceof ImageLayer image)) throw invalid("Image settings require an image layer");
                    if (set.assetId() == null && set.width() == null && set.height() == null) {
                        throw invalid("At least one image field must be provided");
                    }
                    if (set.assetId() != null) requireAsset(candidate, set.assetId(), Asset.Kind.IMAGE);
                    if (set.width() != null) positiveDimension(set.width());
                    if (set.height() != null) positiveDimension(set.height());
                    candidate = LayerEdits.updateLayer(candidate, set.id(), current -> {
                        ImageLayer result = (ImageLayer) current;
                        if (set.assetId() != null) result = result.withAssetId(set.assetId());
                        if (set.width() != null) result = result.withWidth(set.width());
                        if (set.height() != null) result = result.withHeight(set.height());
                        return result;
                    });
                    changes.add("Set image on layer " + set.id());
                }
                case SetSlot set -> {
                    if (!(layer instanceof SlotLayer slot)) throw invalid("Slot settings require a slot layer");
                    if (set.slotName() == null && set.width() == null && set.height() == null) {
                        throw invalid("At least one slot field must be provided");
                    }
                    if (set.slotName() != null && !set.slotName().equals(slot.slotName())) {
                        if (set.slotName().length() > 1024) throw invalid("Slot name is too long");
                        var error = SlotNames.error(candidate, set.slotName());
                        if (error.isPresent()) throw invalid(error.get());
                    }
                    if (set.width() != null && (!Double.isFinite(set.width()) || set.width() < 0)
                            || set.height() != null && (!Double.isFinite(set.height()) || set.height() < 0)) {
                        throw invalid("Invalid slot size");
                    }
                    candidate = LayerEdits.updateLayer(candidate, set.id(), current -> {
                        SlotLayer result = (SlotLayer) current;
                        if (set.slotName() != null) result = result.withSlotName(set.slotName());
                        if (set.width() != null) result = result.withWidth(set.width());
                        if (set.height() != null) result = result.withHeight(set.height());
                        return result;
                    });
                    if (candidate.equals(before)) throw invalid("Slot settings are unchanged");
                    changes.add("Set slot on layer " + set.id());
                }
                case SetVideo set -> {
                    if (!(layer instanceof VideoLayer)) throw invalid("Video settings require a video layer");
                    if (set.assetId() == null && set.width() == null && set.height() == null
                            && set.clipOffset() == null && set.loop() == null && set.muted() == null) {
                        throw invalid("At least one video field must be provided");
                    }
                    if (set.assetId() != null) requireAsset(candidate, set.assetId(), Asset.Kind.VIDEO);
                    if (set.width() != null) positiveDimension(set.width());
                    if (set.height() != null) positiveDimension(set.height());
                    if (set.clipOffset() != null && (!Double.isFinite(set.clipOffset()) || set.clipOffset() < 0)) {
                        throw invalid("Video offset must be finite and nonnegative");
                    }
                    candidate = LayerEdits.updateLayer(candidate, set.id(), current -> {
                        VideoLayer result = (VideoLayer) current;
                        if (set.assetId() != null) result = result.withAssetId(set.assetId());
                        if (set.width() != null) result = result.withWidth(set.width());
                        if (set.height() != null) result = result.withHeight(set.height());
                        if (set.clipOffset() != null) result = result.withClipOffset(set.clipOffset());
                        if (set.loop() != null) result = result.withLoop(set.loop());
                        if (set.muted() != null) result = result.withMuted(set.muted());
                        return result;
                    });
                    changes.add("Set video on layer " + set.id());
                }
                case SetAudio set -> {
                    if (!(layer instanceof AudioLayer)) throw invalid("Audio settings require an audio layer");
                    if (set.assetId() == null && set.clipOffset() == null && set.loop() == null && set.muted() == null) {
                        throw invalid("At least one audio field must be provided");
                    }
                    if (set.assetId() != null) requireAsset(candidate, set.assetId(), Asset.Kind.AUDIO);
                    if (set.clipOffset() != null && (!Double.isFinite(set.clipOffset()) || set.clipOffset() < 0)) {
                        throw invalid("Audio offset must be finite and nonnegative");
                    }
                    candidate = LayerEdits.updateLayer(candidate, set.id(), current -> {
                        AudioLayer result = (AudioLayer) current;
                        if (set.assetId() != null) result = result.withAssetId(set.assetId());
                        if (set.clipOffset() != null) result = result.withClipOffset(set.clipOffset());
                        if (set.loop() != null) result = result.withLoop(set.loop());
                        if (set.muted() != null) result = result.withMuted(set.muted());
                        return result;
                    });
                    changes.add("Set audio on layer " + set.id());
                }
                case SetMask set -> {
                    if (set.mask() != null && !LayerOperations.canMask(candidate, set.id(), set.mask().layerId())) {
                        throw invalid("Mask must be a non-audio sibling and cannot form a cycle");
                    }
                    candidate = LayerEdits.updateLayer(candidate, set.id(), current ->
                            current.withBase(current.base().withMask(set.mask())));
                    changes.add((set.mask() == null ? "Remove" : "Set") + " mask on layer " + set.id());
                }
                case AddEffect set -> {
                    if (set.effect() == null || layer instanceof com.dlsc.animatorfx.model.AudioLayer) {
                        throw invalid("Effects require a visual layer");
                    }
                    validateEffect(set.effect());
                    candidate = editEffects(candidate, set.id(), effects -> effects.add(set.effect()));
                    changes.add("Add effect on layer " + set.id());
                }
                case UpdateEffect set -> {
                    if (layer instanceof com.dlsc.animatorfx.model.AudioLayer) throw invalid("Effects require a visual layer");
                    validateEffectIndex(layer.base(), set.index());
                    if (set.effect() == null) throw invalid("An effect is required");
                    validateEffect(set.effect());
                    candidate = editEffects(candidate, set.id(), effects -> effects.set(set.index(), set.effect()));
                    changes.add("Update effect on layer " + set.id());
                }
                case MoveEffect set -> {
                    if (layer instanceof com.dlsc.animatorfx.model.AudioLayer) throw invalid("Effects require a visual layer");
                    validateEffectIndex(layer.base(), set.from());
                    validateEffectIndex(layer.base(), set.to());
                    candidate = editEffects(candidate, set.id(), effects -> effects.add(set.to(), effects.remove(set.from())));
                    changes.add("Move effect on layer " + set.id());
                }
                case RemoveEffect set -> {
                    if (layer instanceof com.dlsc.animatorfx.model.AudioLayer) throw invalid("Effects require a visual layer");
                    validateEffectIndex(layer.base(), set.index());
                    candidate = editEffects(candidate, set.id(), effects -> effects.remove(set.index()));
                    changes.add("Remove effect on layer " + set.id());
                }
                case SetTrim set -> {
                    if (!(layer instanceof ShapeLayer shape)) throw invalid("Trim requires a shape layer");
                    if (set.trim() != null) validateTrim(set.trim());
                    candidate = LayerEdits.updateLayer(candidate, set.id(), current -> ((ShapeLayer) current).withTrim(set.trim()));
                    changes.add((set.trim() == null ? "Remove" : "Set") + " trim on layer " + set.id());
                }
                case SetMotionPath set -> {
                    if (set.motionPath() != null) {
                        validatePath(set.motionPath().path());
                        validateProgress(set.motionPath().progress());
                    }
                    candidate = LayerEdits.updateLayer(candidate, set.id(), current ->
                            current.withBase(current.base().withMotionPath(set.motionPath())));
                    changes.add((set.motionPath() == null ? "Remove" : "Set") + " motion path on layer " + set.id());
                }
                case ConvertToPath set -> {
                    validTime(set.time(), candidate.duration());
                    if (set.ids().isEmpty() || set.ids().size() > 256) throw invalid("Invalid conversion selection");
                    for (String id : set.ids()) {
                        Layer selected = Layers.find(candidate, id).orElseThrow(() -> invalid("Unknown layer: " + id));
                        for (Layer current = selected; current != null;
                             current = Layers.parentOf(candidate, current.id()).orElse(null)) {
                            if (current.base().locked()) throw invalid("Layer is locked: " + current.id());
                        }
                        if (selected instanceof ShapeLayer shape) {
                            if (shape.geometry() instanceof Geometry.PathGeometry || animatedGeometry(shape)) {
                                throw invalid("Animated or existing path geometry cannot be converted");
                            }
                            candidate = LayerEdits.updateLayer(candidate, id, current -> {
                                ShapeLayer currentShape = (ShapeLayer) current;
                                return currentShape.withGeometry(new Geometry.PathGeometry(
                                        Animatable.of(com.dlsc.animatorfx.model.Geometries.toPath(currentShape.geometry(), set.time()))));
                            });
                        } else {
                            throw invalid("Only shape layers can be converted to paths");
                        }
                    }
                    changes.add("Convert geometry to paths");
                }
                case AddKeyframe add -> {
                    if (!Double.isFinite(add.time()) || add.time() < 0 || add.time() > candidate.duration()) {
                        throw invalid("Keyframe time must be within the document duration");
                    }
                    property(layer, add.property());
                    candidate = KeyframeOperations.add(candidate, add.id(), add.property(), add.time());
                    if (candidate != before) changes.add("Add keyframe on " + add.id() + " at " + add.time());
                }
                case RemoveKeyframes remove -> {
                    var refs = keyframeRefs(layer, remove.property(), remove.keyframeIds());
                    candidate = KeyframeOperations.remove(candidate, refs);
                    if (candidate != before) changes.add("Remove keyframes on " + remove.id());
                }
                case MoveKeyframes move -> {
                    if (!Double.isFinite(move.deltaSeconds())) throw invalid("Keyframe delta must be finite");
                    var refs = keyframeRefs(layer, move.property(), move.keyframeIds());
                    var keys = property(layer, move.property()).value().keyframes();
                    double duration = candidate.duration();
                    for (var key : keys) {
                        if (move.keyframeIds().contains(key.id()) && Math.max(0, key.time() + move.deltaSeconds()) > duration) {
                            throw invalid("Moved keyframe exceeds the document duration");
                        }
                    }
                    candidate = KeyframeOperations.move(candidate, refs, move.deltaSeconds());
                    if (candidate != before) changes.add("Move keyframes on " + move.id());
                }
                case SetEasing ease -> {
                    if (ease.easing() == null) throw invalid("An easing is required");
                    var refs = keyframeRefs(layer, ease.property(), ease.keyframeIds());
                    candidate = KeyframeOperations.easing(candidate, refs, ease.easing());
                    if (candidate != before) changes.add("Change keyframe easing on " + ease.id());
                }
            }
            if (changes.size() > changeStart) {
                changes.set(changes.size() - 1, editDescription(edit, before, candidate));
            }
        }
        AnimationFile result = new AnimationFile(candidate, original.assets());
        NativeModelBudget.check(result);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            AnimationIO.write(result, out);
            AnimationIO.read(new ByteArrayInputStream(out.toByteArray()));
        } catch (AnimationFormatException e) {
            throw new AutomationException(AutomationException.Category.INVALID_DOCUMENT, e.getMessage(), e.jsonPath(), e);
        } catch (IOException | IllegalArgumentException e) {
            throw new AutomationException(AutomationException.Category.INVALID_DOCUMENT, e.getMessage(), null, e);
        }
        return new Candidate(result, changes);
    }

    private static Animation applyTimeline(Animation animation, TimelineEdit edit) throws AutomationException {
        try {
            return switch (edit) {
                case CreateMarker value -> MarkerOperations.create(animation, value.name(), value.start(), value.end());
                case UpdateMarker value -> MarkerOperations.update(animation, value.name(), value.newName(),
                        value.start(), value.end());
                case DeleteMarker value -> MarkerOperations.delete(animation, value.name());
                case CreateCue value -> CueOperations.create(animation, value.cue());
                case UpdateCue value -> CueOperations.update(animation, value.id(), value.name(), value.assetId(),
                        value.time(), value.volume(), value.muted());
                case DeleteCues value -> CueOperations.delete(animation, value.ids());
                case CreateMachine value -> StateMachineOperations.createMachine(animation, value.machine());
                case UpdateMachine value -> StateMachineOperations.updateMachine(animation, value.oldName(), value.machine());
                case DeleteMachine value -> StateMachineOperations.deleteMachine(animation, value.name());
                case CreateState value -> StateMachineOperations.createState(animation, value.machineName(),
                        value.state(), value.initial());
                case UpdateState value -> StateMachineOperations.updateState(animation, value.machineName(),
                        value.oldName(), value.name(), value.marker(), value.loop(), value.x(), value.y(),
                        value.initial(), value.useInitial());
                case DeleteStates value -> StateMachineOperations.deleteStates(animation, value.machineName(), value.names());
                case CreateTransition value -> StateMachineOperations.createTransition(animation,
                        value.machineName(), value.transition());
                case UpdateTransition value -> StateMachineOperations.updateTransition(animation, value.machineName(),
                        value.previous(), value.updated());
                case DeleteTransitions value -> StateMachineOperations.deleteTransitions(animation,
                        value.machineName(), value.transitions());
            };
        } catch (IllegalArgumentException | NullPointerException e) {
            throw invalid(e.getMessage() == null ? "Invalid timeline edit" : e.getMessage());
        }
    }

    private static String documentDescription(Animation before, Animation after) {
        List<String> fields = new ArrayList<>();
        change(fields, "name", before.name(), after.name());
        change(fields, "width", before.width(), after.width());
        change(fields, "height", before.height(), after.height());
        change(fields, "duration", before.duration(), after.duration());
        change(fields, "frame rate", before.frameRate(), after.frameRate());
        change(fields, "background", before.background(), after.background());
        return "Document settings: " + String.join("; ", fields);
    }

    private static String layerChangeDescription(Animation before, Animation after,
                                                 LayerOperations.Operation operation) {
        String selection = layerSelection(before, operation.ids());
        return switch (operation) {
            case LayerOperations.Delete ignored -> "Delete " + selection;
            case LayerOperations.Duplicate ignored -> "Duplicate " + selection;
            case LayerOperations.Move move -> "Move " + selection + " to "
                    + display(move.moves().getFirst().parentId()) + " at index " + move.moves().getFirst().index();
            case LayerOperations.Reorder reorder -> "Reorder " + selection + " using " + reorder.order();
            case LayerOperations.Group group -> "Group " + selection + " as "
                    + quoted(group.name()) + " [id=" + display(group.groupId()) + "]";
            case LayerOperations.Ungroup ignored -> "Ungroup " + selection;
            case LayerOperations.Create create -> {
                Layer added = Layers.find(after, create.layer().id()).orElse(create.layer());
                yield "Create " + layerLabel(added) + " at index " + create.index();
            }
            case LayerOperations.SetBase set -> {
                Layer old = Layers.find(before, set.id()).orElse(null);
                Layer updated = Layers.find(after, set.id()).orElse(null);
                boolean unlocking = old != null && old.base().locked() && updated != null && !updated.base().locked();
                yield (unlocking ? "Unlock " : "Update base of ") + layerLabel(old)
                        + (unlocking ? "" : ": " + baseChanges(old.base(), set.base()));
            }
        };
    }

    private static String layerSelection(Animation animation, List<String> ids) {
        List<String> labels = new ArrayList<>();
        int shown = Math.min(ids.size(), 3);
        for (int i = 0; i < shown; i++) {
            String id = ids.get(i);
            labels.add(Layers.find(animation, id).map(DocumentEdits::layerLabel)
                    .orElse("layer [id=" + display(id) + "]"));
        }
        if (ids.size() > shown) labels.add("and " + (ids.size() - shown) + " more");
        return String.join(", ", labels);
    }

    private static String layerLabel(Layer layer) {
        return "layer " + quoted(layer.name()) + " [id=" + display(layer.id()) + "]";
    }

    private static String baseChanges(LayerBase before, LayerBase after) {
        List<String> fields = new ArrayList<>();
        change(fields, "name", before.name(), after.name());
        change(fields, "visible", before.visible(), after.visible());
        change(fields, "locked", before.locked(), after.locked());
        change(fields, "in point", before.inPoint(), after.inPoint());
        change(fields, "out point", before.outPoint(), after.outPoint());
        change(fields, "transform", before.transform(), after.transform());
        change(fields, "opacity", before.opacity(), after.opacity());
        change(fields, "mask", before.mask(), after.mask());
        change(fields, "effects", before.effects(), after.effects());
        change(fields, "motion path", before.motionPath(), after.motionPath());
        change(fields, "export name", before.exportName(), after.exportName());
        return String.join("; ", fields);
    }

    private static boolean isUnlock(Animation animation, Edit edit) {
        if (!(edit instanceof LayerChange change) || !(change.operation() instanceof LayerOperations.SetBase set)) {
            return false;
        }
        Layer target = Layers.find(animation, set.id()).orElse(null);
        return target != null && target.base().locked() && !set.base().locked()
                && set.base().equals(target.base().withLocked(false));
    }

    private static String timelineDescription(Animation before, Animation after, TimelineEdit edit) {
        return switch (edit) {
            case CreateMarker value -> "Create marker " + quoted(value.name()) + " (" + value.start() + "–" + value.end() + ")";
            case UpdateMarker value -> "Update marker " + quoted(value.name())
                    + (value.newName() == null ? "" : " → " + quoted(value.newName()))
                    + changedBounds(before, after, value.name(), value.newName());
            case DeleteMarker value -> "Delete marker " + quoted(value.name());
            case CreateCue value -> {
                SoundCue cue = value.cue();
                yield "Create sound cue " + quoted(cue.name()) + " [id=" + display(cue.id()) + "]"
                        + " at " + cue.time() + " using asset " + display(cue.assetId())
                        + " (volume " + cue.volume() + ", muted " + cue.muted() + ")";
            }
            case UpdateCue value -> {
                SoundCue old = before.cues().stream().filter(cue -> cue.id().equals(value.id())).findFirst().orElse(null);
                List<String> details = new ArrayList<>();
                if (old != null && value.name() != null) details.add("name " + quoted(old.name())
                        + " → " + quoted(value.name()));
                if (old != null && value.assetId() != null) details.add("asset " + display(old.assetId())
                        + " → " + display(value.assetId()));
                else if (old != null) details.add("asset remains " + display(old.assetId()));
                if (old != null && value.time() != null) details.add("time " + old.time() + " → " + value.time());
                if (old != null && value.volume() != null) details.add("volume " + old.volume() + " → " + value.volume());
                if (old != null && value.muted() != null) details.add("muted " + old.muted() + " → " + value.muted());
                yield "Update sound cue [id=" + display(value.id()) + "]: " + String.join("; ", details);
            }
            case DeleteCues value -> "Delete sound cues " + displayIds(value.ids());
            case CreateMachine value -> "Create state machine " + quoted(value.machine().name())
                    + " with " + value.machine().states().size() + " states and "
                    + value.machine().transitions().size() + " transitions";
            case UpdateMachine value -> "Update state machine " + quoted(value.oldName()) + " → "
                    + quoted(value.machine().name()) + " (" + value.machine().states().size() + " states, "
                    + value.machine().transitions().size() + " transitions)";
            case DeleteMachine value -> "Delete state machine " + quoted(value.name());
            case CreateState value -> "Create state " + quoted(value.state().name()) + " in "
                    + quoted(value.machineName()) + (value.initial() ? " as initial state" : "");
            case UpdateState value -> {
                StateMachine.State old = before.stateMachines().stream()
                        .filter(machine -> machine.name().equals(value.machineName()))
                        .flatMap(machine -> machine.states().stream())
                        .filter(state -> state.name().equals(value.oldName())).findFirst().orElse(null);
                List<String> details = new ArrayList<>();
                if (old != null && value.name() != null) details.add("name " + quoted(old.name())
                        + " → " + quoted(value.name()));
                if (old != null && value.marker() != null) details.add("marker " + display(old.marker())
                        + " → " + display(value.marker()));
                if (old != null && value.loop() != null) details.add("loop " + old.loop() + " → " + value.loop());
                if (old != null && value.x() != null) details.add("x " + old.x() + " → " + value.x());
                if (old != null && value.y() != null) details.add("y " + old.y() + " → " + value.y());
                if (value.initial() != null) {
                    StateMachine previousMachine = before.stateMachines().stream()
                            .filter(machine -> machine.name().equals(value.machineName())).findFirst().orElse(null);
                    StateMachine nextMachine = after.stateMachines().stream()
                            .filter(machine -> machine.name().equals(value.machineName())).findFirst().orElse(null);
                    if (previousMachine != null && nextMachine != null) {
                        details.add("initial state " + previousMachine.initialState() + " → " + nextMachine.initialState());
                    }
                }
                yield "Update state " + quoted(value.oldName()) + " in " + quoted(value.machineName())
                        + ": " + String.join("; ", details);
            }
            case DeleteStates value -> "Delete states " + displayStrings(value.names()) + " from "
                    + quoted(value.machineName());
            case CreateTransition value -> "Create transition in " + quoted(value.machineName()) + ": "
                    + summarize(value.transition());
            case UpdateTransition value -> "Update transition in " + quoted(value.machineName()) + ": "
                    + summarize(value.previous()) + " → " + summarize(value.updated());
            case DeleteTransitions value -> "Delete " + value.transitions().size() + " transitions from "
                    + quoted(value.machineName()) + ": " + summarizeList(value.transitions());
        };
    }

    private static String changedBounds(Animation before, Animation after, String oldName, String newName) {
        var old = before.markers().stream().filter(marker -> marker.name().equals(oldName)).findFirst().orElse(null);
        String updatedName = newName == null ? oldName : newName;
        var updated = after.markers().stream().filter(marker -> marker.name().equals(updatedName)).findFirst().orElse(null);
        return old == null || updated == null ? "" : " (" + old.start() + "–" + old.end()
                + " → " + updated.start() + "–" + updated.end() + ")";
    }

    private static String editDescription(Edit edit, Animation before, Animation after) {
        Layer old = Layers.find(before, edit.id()).orElse(null);
        Layer updated = Layers.find(after, edit.id()).orElse(old);
        String target = old == null ? "layer [id=" + display(edit.id()) + "]" : layerLabel(old);
        return switch (edit) {
            case RenameLayer value -> "Rename " + target + ": " + quoted(old.name()) + " → " + quoted(value.name());
            case SetValue value -> {
                Object oldValue = propertyValue(old, value.property(), value.time());
                Object nextValue = propertyValue(updated, value.property(), value.time());
                yield "Change " + value.property() + " on " + target + " at " + value.time()
                        + ": " + summarize(oldValue) + " → " + summarize(nextValue);
            }
            case SetGeometry value -> "Set geometry on " + target + ": "
                    + summarize(((ShapeLayer) old).geometry()) + " → " + summarize(value.geometry());
            case SetFill value -> "Set fill on " + target + ": " + summarize(layerFill(old))
                    + " → " + summarize(value.paint());
            case SetStroke value -> "Set stroke on " + target + ": " + summarize(layerStroke(old))
                    + " → " + summarize(value.stroke());
            case SetText value -> textDescription(target, (TextLayer) old, value.text(), value.fontFamily(),
                    value.fontAssetId(), value.fontSize(), value.fontWeight(), value.italic(), value.alignment(), true);
            case SetTextPartial value -> textDescription(target, (TextLayer) old, value.text(), value.fontFamily(),
                    value.fontAssetId(), value.fontSize(), value.fontWeight(), value.italic(), value.alignment(),
                    value.fontAssetSupplied());
            case SetImage value -> {
                ImageLayer image = (ImageLayer) old;
                List<String> details = new ArrayList<>();
                if (value.assetId() != null) details.add("asset " + display(image.assetId())
                        + " → " + display(value.assetId()));
                if (value.width() != null) details.add("width " + image.width() + " → " + value.width());
                if (value.height() != null) details.add("height " + image.height() + " → " + value.height());
                yield "Update image on " + target + ": " + String.join("; ", details);
            }
            case SetVideo value -> {
                VideoLayer video = (VideoLayer) old;
                List<String> details = new ArrayList<>();
                if (value.assetId() != null) details.add("asset " + display(video.assetId())
                        + " → " + display(value.assetId()));
                if (value.width() != null) details.add("width " + video.width() + " → " + value.width());
                if (value.height() != null) details.add("height " + video.height() + " → " + value.height());
                if (value.clipOffset() != null) details.add("clip offset " + video.clipOffset() + " → " + value.clipOffset());
                if (value.loop() != null) details.add("loop " + video.loop() + " → " + value.loop());
                if (value.muted() != null) details.add("muted " + video.muted() + " → " + value.muted());
                yield "Update video on " + target + ": " + String.join("; ", details);
            }
            case SetAudio value -> {
                AudioLayer audio = (AudioLayer) old;
                List<String> details = new ArrayList<>();
                if (value.assetId() != null) details.add("asset " + display(audio.assetId())
                        + " → " + display(value.assetId()));
                if (value.clipOffset() != null) details.add("clip offset " + audio.clipOffset() + " → " + value.clipOffset());
                if (value.loop() != null) details.add("loop " + audio.loop() + " → " + value.loop());
                if (value.muted() != null) details.add("muted " + audio.muted() + " → " + value.muted());
                yield "Update audio on " + target + ": " + String.join("; ", details);
            }
            case SetSlot value -> {
                SlotLayer slot = (SlotLayer) old;
                List<String> details = new ArrayList<>();
                if (value.slotName() != null) details.add("name " + quoted(slot.slotName())
                        + " → " + quoted(value.slotName()));
                if (value.width() != null) details.add("width " + slot.width() + " → " + value.width());
                if (value.height() != null) details.add("height " + slot.height() + " → " + value.height());
                yield "Update slot on " + target + ": " + String.join("; ", details);
            }
            case SetMask value -> (value.mask() == null ? "Remove" : "Set") + " mask on " + target
                    + (value.mask() == null ? "" : " to " + summarize(value.mask()));
            case AddEffect value -> "Add effect to " + target + ": " + summarize(value.effect());
            case UpdateEffect value -> "Update effect " + value.index() + " on " + target + ": " + summarize(value.effect());
            case MoveEffect value -> "Move effect on " + target + " from " + value.from() + " to " + value.to();
            case RemoveEffect value -> "Remove effect " + value.index() + " from " + target;
            case SetTrim value -> (value.trim() == null ? "Remove" : "Set") + " trim on " + target
                    + (value.trim() == null ? "" : " (" + summarize(value.trim()) + ")");
            case SetMotionPath value -> (value.motionPath() == null ? "Remove" : "Set") + " motion path on " + target
                    + (value.motionPath() == null ? "" : " (" + summarize(value.motionPath()) + ")");
            case ConvertToPath value -> "Convert geometry to paths for " + layerSelection(before, value.ids())
                    + " at " + value.time();
            case AddKeyframe value -> "Add " + value.property() + " keyframe on " + target + " at " + value.time();
            case RemoveKeyframes value -> "Remove " + value.keyframeIds().size() + " " + value.property()
                    + " keyframes from " + target + ": " + displayIds(value.keyframeIds());
            case MoveKeyframes value -> "Move " + value.keyframeIds().size() + " " + value.property()
                    + " keyframes on " + target + " by " + value.deltaSeconds() + " seconds";
            case SetEasing value -> "Set " + value.easing() + " easing for " + value.keyframeIds().size()
                    + " " + value.property() + " keyframes on " + target;
            default -> "Update " + target + " with " + edit.getClass().getSimpleName();
        };
    }

    private static Object layerFill(Layer layer) {
        return layer instanceof ShapeLayer shape ? shape.fill() : ((TextLayer) layer).fill();
    }

    private static Object propertyValue(Layer layer, String key, double time) {
        for (PropertyRef property : LayerProperties.list(layer)) {
            if (property.key().equals(key)) return property.value().at(time);
        }
        return null;
    }

    private static String textDescription(String target, TextLayer old, String text, String fontFamily,
                                          String fontAssetId, Double fontSize, TextLayer.Weight fontWeight,
                                          Boolean italic, TextLayer.Align alignment, boolean fontAssetSupplied) {
        List<String> details = new ArrayList<>();
        if (text != null) details.add("text " + quoted(old.text()) + " → " + quoted(text));
        if (fontFamily != null) details.add("font family " + quoted(old.fontFamily()) + " → " + quoted(fontFamily));
        if (fontAssetSupplied) details.add("font asset " + display(old.fontAssetId()) + " → " + display(fontAssetId));
        if (fontSize != null) details.add("font size " + summarize(old.fontSize()) + " → " + fontSize);
        if (fontWeight != null) details.add("font weight " + old.fontWeight() + " → " + fontWeight);
        if (italic != null) details.add("italic " + old.italic() + " → " + italic);
        if (alignment != null) details.add("alignment " + old.alignment() + " → " + alignment);
        return "Update text on " + target + ": " + String.join("; ", details);
    }

    private static Object layerStroke(Layer layer) {
        return layer instanceof ShapeLayer shape ? shape.stroke() : ((TextLayer) layer).stroke();
    }

    private static void change(List<String> fields, String name, Object before, Object after) {
        if (!Objects.equals(before, after)) fields.add(name + " " + summarize(before) + " → " + summarize(after));
    }

    private static String summarize(Object value) {
        if (value == null) return "none";
        if (value instanceof String text) return quoted(text);
        if (value instanceof Animatable<?> animated) {
            return animated.keyframes().isEmpty() ? "constant " + summarize(animated.at(0))
                    : "animated (" + animated.keyframes().size() + " keyframes; details summarized)";
        }
        if (value instanceof List<?> list) return list.size() + " items (details summarized)";
        if (value instanceof TextLayer text) return "text layer " + quoted(text.text());
        if (value instanceof StateMachine.Transition transition) {
            return quoted(transition.source()) + " → " + quoted(transition.target())
                    + (transition.event() == null ? " on completion" : " on event " + quoted(transition.event()));
        }
        if (value instanceof StateMachine.State state) {
            return "state " + quoted(state.name()) + " at marker " + quoted(state.marker())
                    + " (loop " + state.loop() + ")";
        }
        if (value instanceof StateMachine machine) {
            return "state machine " + quoted(machine.name()) + " (" + machine.states().size()
                    + " states, " + machine.transitions().size() + " transitions)";
        }
        if (value instanceof Geometry.PathGeometry) return "path geometry (details summarized)";
        if (value instanceof Geometry.Rect rect) return "rectangle size " + summarize(rect.size())
                + ", corner radius " + summarize(rect.cornerRadius());
        if (value instanceof Geometry.Ellipse ellipse) return "ellipse size " + summarize(ellipse.size());
        if (value instanceof Geometry.Line line) return "line " + summarize(line.start()) + " to " + summarize(line.end());
        if (value instanceof Geometry.Polygon polygon) return "polygon " + polygon.sides()
                + " sides, radius " + summarize(polygon.radius());
        if (value instanceof Geometry.Star star) return "star " + star.points() + " points, outer radius "
                + summarize(star.outerRadius()) + ", inner radius " + summarize(star.innerRadius());
        if (value instanceof Paint.LinearGradient gradient) return "linear gradient " + summarize(gradient.start())
                + " to " + summarize(gradient.end()) + ", " + gradientStops(gradient.stops());
        if (value instanceof Paint.RadialGradient gradient) return "radial gradient center " + summarize(gradient.center())
                + ", radius " + gradient.radius() + ", " + gradientStops(gradient.stops());
        if (value instanceof Paint.Solid solid) return "solid " + summarize(solid.color());
        if (value instanceof Paint.None) return "no paint";
        if (value instanceof Vec2 vector) return "(" + vector.x() + ", " + vector.y() + ")";
        if (value instanceof Rgba color) return color.toHex() + " " + color;
        if (value instanceof Number || value instanceof Boolean || value instanceof Enum<?>) {
            return ApprovalText.display(value.toString(), 128);
        }
        return value.getClass().getSimpleName() + " (details summarized)";
    }

    private static String gradientStops(List<Paint.Stop> stops) {
        if (stops.size() > 3) return stops.size() + " stops (details summarized)";
        return "stops [" + stops.stream().map(stop -> stop.offset() + ": " + summarize(stop.color()))
                .collect(java.util.stream.Collectors.joining(", ")) + "]";
    }

    private static String quoted(String value) {
        return "“" + ApprovalText.display(value, 96) + "”";
    }

    private static String display(String value) {
        return ApprovalText.display(Objects.requireNonNullElse(value, "(none)"), 96);
    }

    private static String displayIds(List<String> ids) {
        return displayStrings(ids);
    }

    private static String displayStrings(List<String> values) {
        int shown = Math.min(values.size(), 5);
        List<String> display = values.subList(0, shown).stream().map(DocumentEdits::quoted).toList();
        if (values.size() > shown) {
            var result = new ArrayList<>(display);
            result.add("and " + (values.size() - shown) + " more");
            return String.join(", ", result);
        }
        return String.join(", ", display);
    }

    private static String summarizeList(List<?> values) {
        return values.stream().limit(3).map(DocumentEdits::summarize)
                .collect(java.util.stream.Collectors.joining(", "))
                + (values.size() > 3 ? ", and " + (values.size() - 3) + " more" : "");
    }


    public static void save(Result result) throws AutomationException {
        Objects.requireNonNull(result, "result");
        try {
            String actual = currentRevision(result.base.source());
            if (!actual.equals(result.base.revision())) {
                throw new AutomationException(AutomationException.Category.CONFLICT, "The source file has changed");
            }
            AnimationIO.write(result.file, result.base.source());
        } catch (NoSuchFileException e) {
            throw new AutomationException(AutomationException.Category.CONFLICT, "The source file no longer exists", null, e);
        } catch (IOException e) {
            throw new AutomationException(AutomationException.Category.IO, e.getMessage(), null, e);
        }
    }

    private static String currentRevision(Path source) throws IOException, AutomationException {
        try (var input = Files.newInputStream(source)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            long total = 0;
            for (int count; (count = input.read(buffer)) != -1; ) {
                total += count;
                if (total > BoundedAnimationIO.Limits.DEFAULT.inputBytes()) {
                    throw new AutomationException(AutomationException.Category.RESOURCE_LIMIT,
                            "Source exceeds the configured input limit");
                }
                digest.update(buffer, 0, count);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static Object checkedValue(PropertyRef property, Object value) throws AutomationException {
        return switch (property.type()) {
            case NUMBER -> {
                if (!(value instanceof Number n) || !Double.isFinite(n.doubleValue())) {
                    throw invalid("Property " + property.key() + " needs a finite number");
                }

                yield n.doubleValue();
            }

            case VEC2 -> {
                if (!(value instanceof Vec2 v) || !Double.isFinite(v.x()) || !Double.isFinite(v.y())) {
                    throw invalid("Property " + property.key() + " needs a finite two-number vector");
                }
                yield v;
            }
            case COLOR -> {
                if (!(value instanceof Rgba color) || !unit(color.r()) || !unit(color.g())
                        || !unit(color.b()) || !unit(color.a())) {
                    throw invalid("Property " + property.key() + " needs an RGBA color in 0..1");
                }
                yield color;
            }
            case PAINT -> {
                if (!(value instanceof Paint)) throw invalid("Property " + property.key() + " needs a paint");
                yield value;
            }
            case PATH -> {
                if (!(value instanceof PathData)) throw invalid("Property " + property.key() + " needs a path");
                yield value;
            }
        };
    }

    private static void positiveDimension(double value) throws AutomationException {
        if (!Double.isFinite(value) || value < 1) throw invalid("Media dimensions must be finite and at least 1");
    }

    private static void requireAsset(Animation animation, String id, Asset.Kind kind) throws AutomationException {
        Asset asset = animation.assets().stream().filter(value -> value.id().equals(id)).findFirst()
                .orElseThrow(() -> invalid("Unknown asset: " + id));
        if (asset.kind() != kind) throw invalid("The selected asset has the wrong kind");
    }

    private static void validTime(double time, double duration) throws AutomationException {
        if (!Double.isFinite(time) || time < 0 || time > duration) throw invalid("Time must be within the document duration");
    }

    private static void validateEffectIndex(LayerBase base, int index) throws AutomationException {
        if (index < 0 || index >= base.effects().size()) throw invalid("Effect index is out of range");
    }

    private static Animation editEffects(Animation animation, String id,
                                         java.util.function.Consumer<List<Effect>> edit) {
        return LayerEdits.updateLayer(animation, id, layer -> {
            List<Effect> effects = new ArrayList<>(layer.base().effects());
            edit.accept(effects);
            return layer.withBase(layer.base().withEffects(effects));
        });
    }

    private static void validateTrim(Trim trim) throws AutomationException {
        for (Animatable<Double> value : List.of(trim.start(), trim.end(), trim.offset())) {
            if (!validAnimatable(value, 0, 1)) throw invalid("Trim values must be finite and within 0..1");
        }
    }

    private static void validateProgress(Animatable<Double> value) throws AutomationException {
        if (!validAnimatable(value, 0, 1)) throw invalid("Motion progress must be finite and within 0..1");
    }

    private static boolean validAnimatable(Animatable<Double> value, double min, double max) {
        return !value.isAnimated()
                ? Double.isFinite(value.at(0)) && value.at(0) >= min && value.at(0) <= max
                : value.keyframes().stream().allMatch(k -> Double.isFinite(k.value()) && k.value() >= min && k.value() <= max);
    }

    private static void validatePath(PathData path) throws AutomationException {
        if (path == null || path.contours().size() > 2048) throw invalid("Invalid path");
        for (PathData.Contour contour : path.contours()) {
            if (contour.vertices().isEmpty() || contour.vertices().size() > 16384
                    || (contour.closed() && contour.vertices().size() < 2)) {
                throw invalid("Invalid path contour");
            }
            for (PathData.Vertex vertex : contour.vertices()) {
                for (Vec2 point : List.of(vertex.point(), vertex.in(), vertex.out())) {
                    if (!Double.isFinite(point.x()) || !Double.isFinite(point.y())) throw invalid("Path coordinates must be finite");
                }
            }
        }
    }

    private static void validateGeometry(Geometry geometry) throws AutomationException {
        switch (geometry) {
            case Geometry.Rect rect -> {
                finiteAnimatable(rect.size());
                finiteAnimatable(rect.cornerRadius(), 0, Double.POSITIVE_INFINITY);
            }
            case Geometry.Ellipse ellipse -> finiteAnimatable(ellipse.size());
            case Geometry.Line line -> {
                finiteAnimatable(line.start());
                finiteAnimatable(line.end());
            }
            case Geometry.Polygon polygon -> {
                if (polygon.sides() < 3) throw invalid("A polygon needs at least three sides");
                finiteAnimatable(polygon.radius(), 0, Double.POSITIVE_INFINITY);
            }
            case Geometry.Star star -> {
                if (star.points() < 2) throw invalid("A star needs at least two points");
                finiteAnimatable(star.outerRadius(), 0, Double.POSITIVE_INFINITY);
                finiteAnimatable(star.innerRadius(), 0, Double.POSITIVE_INFINITY);
            }
            case Geometry.PathGeometry path -> {
                validatePath(path.path().at(0));
                if (path.path().isAnimated()) throw invalid("Animated geometry paths are not accepted");
            }
        }
    }

    private static void finiteAnimatable(Animatable<Vec2> value) throws AutomationException {
        if (!value.isAnimated()) {
            if (!Double.isFinite(value.at(0).x()) || !Double.isFinite(value.at(0).y())) throw invalid("Geometry values must be finite");
        } else if (value.keyframes().stream().anyMatch(k -> !Double.isFinite(k.value().x()) || !Double.isFinite(k.value().y()))) {
            throw invalid("Geometry values must be finite");
        }
    }

    private static void finiteAnimatable(Animatable<Double> value, double min, double max) throws AutomationException {
        if (!value.isAnimated()) {
            if (!Double.isFinite(value.at(0)) || value.at(0) < min || value.at(0) > max) throw invalid("Geometry values are out of range");
        } else if (value.keyframes().stream().anyMatch(k -> !Double.isFinite(k.value()) || k.value() < min || k.value() > max)) {
            throw invalid("Geometry values are out of range");
        }
    }

    private static void validatePaint(Paint paint) throws AutomationException {
        switch (paint) {
            case Paint.None ignored -> {
            }
            case Paint.Solid solid -> validateColor(solid.color());
            case Paint.LinearGradient gradient -> {
                finiteVec(gradient.start());
                finiteVec(gradient.end());
                validateStops(gradient.stops());
            }
            case Paint.RadialGradient gradient -> {
                finiteVec(gradient.center());
                if (!Double.isFinite(gradient.radius()) || gradient.radius() <= 0) throw invalid("Gradient radius must be positive");
                validateStops(gradient.stops());
            }
        }
    }

    private static void validateStops(List<Paint.Stop> stops) throws AutomationException {
        if (stops.size() < 2 || stops.size() > 2048) throw invalid("A gradient needs 2..2048 stops");
        double previous = -1;
        for (Paint.Stop stop : stops) {
            if (!Double.isFinite(stop.offset()) || stop.offset() < 0 || stop.offset() > 1 || stop.offset() < previous) {
                throw invalid("Gradient stops must be ordered in 0..1");
            }
            validateColor(stop.color());
            previous = stop.offset();
        }
    }

    private static void validateColor(Rgba color) throws AutomationException {
        if (!unit(color.r()) || !unit(color.g()) || !unit(color.b()) || !unit(color.a())) {
            throw invalid("Color channels must be within 0..1");
        }
    }

    private static void finiteVec(Vec2 value) throws AutomationException {
        if (!Double.isFinite(value.x()) || !Double.isFinite(value.y())) throw invalid("Coordinates must be finite");
    }

    private static void validateStroke(Stroke stroke) throws AutomationException {
        validatePaint(stroke.paint().at(0));
        finiteAnimatable(stroke.width(), 0, Double.POSITIVE_INFINITY);
        finiteAnimatable(stroke.dashOffset(), Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
        if (!Double.isFinite(stroke.miterLimit()) || stroke.miterLimit() < 0 || stroke.dashArray().size() > 2048
                || stroke.dashArray().stream().anyMatch(v -> !Double.isFinite(v) || v < 0)) {
            throw invalid("Invalid stroke metrics");
        }
    }

    private static void validateEffect(Effect effect) throws AutomationException {
        switch (effect) {
            case Effect.Blur blur -> finiteAnimatable(blur.radius(), 0, Double.POSITIVE_INFINITY);
            case Effect.Glow glow -> finiteAnimatable(glow.level(), 0, Double.POSITIVE_INFINITY);
            case Effect.DropShadow shadow -> {
                validateColor(shadow.color().at(0));
                finiteAnimatable(shadow.radius(), 0, Double.POSITIVE_INFINITY);
                finiteAnimatable(shadow.offsetX(), Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
                finiteAnimatable(shadow.offsetY(), Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
                finiteAnimatable(shadow.spread(), 0, Double.POSITIVE_INFINITY);
            }
        }
    }

    private static boolean animatedGeometry(ShapeLayer shape) {
        return LayerProperties.list(shape).stream()
                .filter(p -> p.key().startsWith("geometry."))
                .anyMatch(p -> p.value().isAnimated());
    }

    private static boolean unit(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }

    private static PropertyRef property(Layer layer, String key) throws AutomationException {
        return LayerProperties.list(layer).stream().filter(p -> p.key().equals(key)).findFirst()
                .orElseThrow(() -> invalid("Unknown property: " + key));
    }

    private static List<KeyframeOperations.Ref> keyframeRefs(Layer layer, String key, List<String> ids)
            throws AutomationException {
        var value = property(layer, key).value();
        if (ids.isEmpty() || ids.size() != new java.util.HashSet<>(ids).size()) {
            throw invalid("Provide a nonempty list of distinct keyframe IDs");
        }
        for (String id : ids) {
            if (value.keyframes().stream().noneMatch(k -> k.id().equals(id))) throw invalid("Unknown keyframe: " + id);
        }
        return ids.stream().map(id -> new KeyframeOperations.Ref(layer.id(), key, id)).toList();
    }

    private static AutomationException invalid(String message) {
        return new AutomationException(AutomationException.Category.INVALID_INPUT, message);
    }
}
