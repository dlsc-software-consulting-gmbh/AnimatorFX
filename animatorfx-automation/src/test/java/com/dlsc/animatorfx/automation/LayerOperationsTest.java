package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.GroupLayer;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.Mask;
import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.ShapeLayer;
import com.dlsc.animatorfx.model.Vec2;
import com.dlsc.animatorfx.model.io.AnimationFile;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LayerOperationsTest {
    @Test
    void duplicationPreservesHierarchyAndRemapsMaskAndKeyframeIds() {
        Layer mask = shape("mask");
        Layer masked = shape("content").withBase(LayerBase.create("content", 1).withId("content")
                .withMask(new Mask("mask", Mask.Mode.ALPHA)).withExportName("exported")
                .withOpacity(Animatable.of(1.0).withKeyframe(0, 0.5, com.dlsc.animatorfx.model.Easing.LINEAR)));
        var source = Animation.create("test", 100, 100, 1).withLayers(List.of(
                new GroupLayer(LayerBase.create("group", 1).withId("group"), List.of(mask, masked))));
        var result = LayerOperations.duplicateLayers(source, List.of("group", "content"));
        assertEquals(2, result.layers().size());
        var copy = (GroupLayer) result.layers().getLast();
        assertEquals(2, copy.children().size());
        assertNotEquals("group", copy.id());
        assertEquals(copy.children().getFirst().id(), copy.children().getLast().base().mask().layerId());
        assertEquals("", copy.children().getLast().base().exportName());
        assertNotEquals(masked.base().opacity().keyframes().getFirst().id(),
                copy.children().getLast().base().opacity().keyframes().getFirst().id());
        assertEquals(1, source.layers().size());
    }

    @Test
    void movingMaskedSiblingsTogetherPreservesTheirRelationship() {
        Layer mask = shape("mask");
        Layer masked = shape("content").withBase(LayerBase.create("content", 1).withId("content")
                .withMask(new Mask("mask", Mask.Mode.ALPHA)));
        var source = Animation.create("test", 100, 100, 1).withLayers(List.of(mask, masked,
                new GroupLayer(LayerBase.create("group", 1).withId("group"), List.of())));
        var result = LayerOperations.moveLayers(source, List.of(new LayerOperations.LayerMove("mask", "group", 0),
                new LayerOperations.LayerMove("content", "group", 1)));
        assertEquals("mask", Layers.find(result, "content").orElseThrow().base().mask().layerId());
        result = LayerOperations.moveLayer(result, "mask", null, 0);
        assertNull(Layers.find(result, "content").orElseThrow().base().mask());
    }

    @Test
    void groupingAndUngroupingRetainOrderAndBakeStaticGroupTransform() {
        var source = Animation.create("test", 100, 100, 1).withLayers(List.of(shape("a"), shape("b"), shape("c")));
        var grouped = LayerOperations.groupLayers(source, List.of("a", "c"), "group", "Group");
        assertEquals(List.of("b", "group"), grouped.layers().stream().map(Layer::id).toList());
        var group = (GroupLayer) grouped.layers().getLast();
        grouped = grouped.withLayers(List.of(grouped.layers().getFirst(), group.withBase(group.base()
                .withTransform(group.base().transform().withPosition(Animatable.of(new Vec2(10, 20)))))));
        var result = LayerOperations.ungroupLayers(grouped, List.of("group"));
        assertEquals(List.of("b", "a", "c"), result.layers().stream().map(Layer::id).toList());
        assertEquals(new Vec2(10, 20), result.layers().get(1).base().transform().position().at(0));
    }

    @Test
    void explicitlyUnlocksOnlyTheTargetAndAllowsALaterStagedEdit() throws Exception {
        ShapeLayer locked = shape("locked").withBase(shape("locked").base().withLocked(true));
        Animation source = Animation.create("test", 100, 100, 1).withLayers(List.of(locked, shape("other")));

        Animation unlocked = LayerOperations.apply(source,
                new LayerOperations.SetBase("locked", locked.base().withLocked(false)));
        assertFalse(Layers.find(unlocked, "locked").orElseThrow().base().locked());
        AnimationFile stagedEdit = com.dlsc.animatorfx.automation.DocumentEdits.apply(
                new com.dlsc.animatorfx.model.io.AnimationFile(unlocked, java.util.Map.of()),
                List.of(new com.dlsc.animatorfx.automation.DocumentEdits.RenameLayer("locked", "Edited"))).file();

        assertEquals("Edited", Layers.find(stagedEdit.animation(), "locked").orElseThrow().name());
        assertTrue(Layers.find(source, "locked").orElseThrow().base().locked());
        assertEquals("locked", Layers.find(source, "locked").orElseThrow().name());
    }

    @Test
    void unlockPreservesUnchangedNativeRangeBeyondShortenedDocument() throws Exception {
        ShapeLayer locked = shape("locked").withBase(shape("locked").base().withLocked(true));
        Animation source = Animation.create("shortened", 100, 100, 0.5).withLayers(List.of(locked));
        Animation unlocked = LayerOperations.apply(source,
                new LayerOperations.SetBase("locked", locked.base().withLocked(false)));
        assertEquals(locked.base().withLocked(false), unlocked.layers().getFirst().base());
        assertThrows(AutomationException.class, () -> LayerOperations.apply(source,
                new LayerOperations.SetBase("locked", locked.base().withLocked(false).withOutPoint(2))));
        assertThrows(AutomationException.class, () -> LayerOperations.apply(unlocked,
                new LayerOperations.SetBase("locked", unlocked.layers().getFirst().base().withOutPoint(2))));
        assertTrue(source.layers().getFirst().base().locked());
    }

    @Test
    void rejectsUnlockingWithOtherBaseChangesAncestorsOrSimultaneousEditsAtomically() {
        ShapeLayer locked = shape("locked").withBase(shape("locked").base().withLocked(true));
        GroupLayer lockedGroup = new GroupLayer(LayerBase.create("group", 1).withId("group").withLocked(true),
                List.of(shape("child")));
        Animation source = Animation.create("test", 100, 100, 1)
                .withLayers(List.of(locked, shape("other"), lockedGroup));

        assertThrows(AutomationException.class, () -> LayerOperations.apply(source,
                new LayerOperations.SetBase("locked", locked.base().withLocked(false).withName("Changed"))));
        assertThrows(AutomationException.class, () -> LayerOperations.apply(source,
                new LayerOperations.SetBase("child", Layers.find(source, "child").orElseThrow().base().withLocked(true))));
        assertThrows(AutomationException.class, () -> com.dlsc.animatorfx.automation.DocumentEdits.apply(
                new com.dlsc.animatorfx.model.io.AnimationFile(source, java.util.Map.of()), List.of(
                        new com.dlsc.animatorfx.automation.DocumentEdits.LayerChange(
                                new LayerOperations.SetBase("locked", locked.base().withLocked(false))),
                        new com.dlsc.animatorfx.automation.DocumentEdits.RenameLayer("other", "Changed"))));

        assertTrue(Layers.find(source, "locked").orElseThrow().base().locked());
        assertEquals("other", Layers.find(source, "other").orElseThrow().name());
    }

    private static ShapeLayer shape(String id) {
        return new ShapeLayer(LayerBase.create(id, 1).withId(id),
                new Geometry.Rect(Animatable.of(new Vec2(10, 20)), Animatable.of(0.0)),
                Animatable.of(new Paint.None()), null, null);
    }
}
