package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.GroupLayer;
import com.dlsc.animatorfx.model.ImageLayer;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.LayerProperties;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.Rgba;
import com.dlsc.animatorfx.model.ShapeLayer;
import com.dlsc.animatorfx.model.Vec2;
import com.dlsc.animatorfx.model.VideoLayer;
import com.dlsc.animatorfx.model.SlotLayer;
import com.dlsc.animatorfx.model.Transform;
import com.dlsc.animatorfx.model.Keyframe;
import com.dlsc.animatorfx.model.Easing;
import com.dlsc.animatorfx.model.io.AnimationFile;
import com.dlsc.animatorfx.model.io.AnimationIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DocumentEditsTest {

    @TempDir
    Path directory;

    private AnimationFile settingsDocument() {
        var keyed = Animatable.keyframed(List.of(new Keyframe<>("key-1", 0.5, 0.7, Easing.HOLD)));
        var slot = new SlotLayer(LayerBase.create("Slot", 2).withId("slot").withOpacity(keyed),
                "avatar", 20, 30, Transform.at(4, 5));
        var locked = new SlotLayer(LayerBase.create("Nested", 2).withId("nested-slot"),
                "other", 10, 10, Transform.IDENTITY);
        var group = new GroupLayer(LayerBase.create("Locked", 2).withId("locked").withLocked(true), List.of(locked));
        var asset = new Asset("image", Asset.Kind.IMAGE, "assets/image.png", "Image");
        return new AnimationFile(Animation.create("Original", 100, 200, 2).withFrameRate(24)
                .withBackground(Rgba.parse("#11223344")).withLayers(List.of(slot, group)).withAssets(List.of(asset)),
                Map.of("image", new byte[]{1, 2, 3}));
    }

    @Test
    void settingsPreserveUnspecifiedNativeContentAndSource() throws Exception {
        AnimationFile source = settingsDocument();
        var audio = new Asset("audio", Asset.Kind.AUDIO, "assets/audio.wav", "Audio");
        var marker = new com.dlsc.animatorfx.model.Marker("walk", 0, 1);
        var cue = new com.dlsc.animatorfx.model.SoundCue("cue", "Cue", 0.5, "audio", 0.8, false);
        var state = new com.dlsc.animatorfx.model.StateMachine.State("idle", "walk", true, 0, 0);
        var machine = new com.dlsc.animatorfx.model.StateMachine("machine", "idle", List.of(state), List.of());
        source = new AnimationFile(source.animation().withAssets(List.of(source.animation().assets().getFirst(), audio))
                .withMarkers(List.of(marker)).withCues(List.of(cue)).withStateMachines(List.of(machine)),
                Map.of("image", new byte[]{1, 2, 3}, "audio", new byte[]{4, 5}));
        var result = DocumentEdits.apply(source, List.of(
                new DocumentEdits.SetDocument("  Edited  ", 300.0, null, 3.0, null, Rgba.parse("#AABBCC00")),
                new DocumentEdits.SetSlot("slot", "newName", null, 0.0))).file();
        var animation = result.animation();
        assertEquals("Edited", animation.name());
        assertEquals(300, animation.width());
        assertEquals(200, animation.height());
        assertEquals(24, animation.frameRate());
        assertEquals(3, animation.duration());
        assertEquals(Rgba.parse("#AABBCC00"), animation.background());
        var slot = (SlotLayer) Layers.find(animation, "slot").orElseThrow();
        assertEquals("newName", slot.slotName());
        assertEquals(20, slot.width());
        assertEquals(0, slot.height());
        assertEquals(Transform.at(4, 5), slot.restTransform());
        assertEquals("key-1", slot.base().opacity().keyframes().getFirst().id());
        assertEquals(source.animation().layers().get(1), animation.layers().get(1));
        assertEquals(source.animation().assets(), animation.assets());
        assertEquals(List.of(marker), animation.markers());
        assertEquals(List.of(cue), animation.cues());
        assertEquals(List.of(machine), animation.stateMachines());
        assertArrayEquals(new byte[]{1, 2, 3}, result.assets().get("image"));
        assertArrayEquals(new byte[]{4, 5}, result.assets().get("audio"));
        assertEquals("Original", source.animation().name());
        assertEquals("avatar", ((SlotLayer) source.animation().layers().getFirst()).slotName());
    }

    @Test
    void settingsAcceptBoundaryValuesAndPreserveTransparentBackground() throws Exception {
        var source = new AnimationFile(Animation.create("Original", 100, 100, 2), Map.of());
        var updated = DocumentEdits.apply(source, List.of(new DocumentEdits.SetDocument(
                "x".repeat(1024), 1.0, 100000.0, 0.0, 1.0, null))).file().animation();
        assertEquals("x".repeat(1024), updated.name());
        assertEquals(1, updated.width());
        assertEquals(100000, updated.height());
        assertEquals(1, updated.frameRate());
        assertEquals(1, updated.duration());
        assertEquals(Rgba.TRANSPARENT, updated.background());
    }

    @Test
    void durationUsesEditorOneFrameMinimum() throws Exception {
        var source = settingsDocument();
        var updated = DocumentEdits.apply(source, List.of(
                new DocumentEdits.SetDocument(null, null, null, -1.0, 60.0, null))).file();
        assertEquals(1.0 / 60, updated.animation().duration());
    }

    @Test
    void rejectsColorChannelsOutsideNativeRange() {
        var source = settingsDocument();
        assertThrows(AutomationException.class, () -> DocumentEdits.apply(source, List.of(
                new DocumentEdits.SetDocument(null, null, null, null, null, new Rgba(1.1, 0, 0, 1)))));
    }

    @Test
    void approvalDescriptionsIdentifyDeletedLayersAndDocumentValueChanges() throws Exception {
        AnimationFile source = settingsDocument();
        var deleted = DocumentEdits.apply(source,
                List.of(new DocumentEdits.LayerChange(new com.dlsc.animatorfx.automation.LayerOperations.Delete(
                        List.of("slot")))));
        String deletion = String.join("\n", deleted.changes());
        assertTrue(deletion.contains("Slot"), deletion);
        assertTrue(deletion.contains("id=slot"), deletion);
        assertFalse(deletion.contains("(1 layers)"), deletion);

        var changed = DocumentEdits.apply(source, List.of(new DocumentEdits.SetDocument(
                "Revised", 300.0, null, null, null, null)));
        String settings = String.join("\n", changed.changes());
        assertTrue(settings.contains("Original"), settings);
        assertTrue(settings.contains("Revised"), settings);
        assertTrue(settings.contains("100"), settings);
        assertTrue(settings.contains("300"), settings);
    }

    @Test
    void approvalDescriptionsExposeSmallPaintAndGeometryValues() throws Exception {
        var red = new Paint.Solid(Rgba.parse("#FF0000"));
        var blue = new Paint.Solid(Rgba.parse("#0000FF"));
        var shape = new ShapeLayer(LayerBase.create("Shape", 1).withId("shape"),
                new Geometry.Rect(Animatable.of(new Vec2(10, 20)), Animatable.of(2.0)),
                Animatable.of(red), null, null);
        var source = new AnimationFile(Animation.create("test", 100, 100, 1).withLayers(List.of(shape)), Map.of());
        String fill = DocumentEdits.apply(source, List.of(new DocumentEdits.SetFill("shape", blue, 0, false)))
                .changes().getFirst();
        assertTrue(fill.contains("#FF0000") && fill.contains("#0000FF"), fill);
        String geometry = DocumentEdits.apply(source, List.of(new DocumentEdits.SetGeometry("shape",
                new Geometry.Rect(Animatable.of(new Vec2(30, 40)), Animatable.of(4.0)), 0, false)))
                .changes().getFirst();
        for (String value : List.of("10.0", "20.0", "30.0", "40.0", "2.0", "4.0")) {
            assertTrue(geometry.contains(value), geometry);
        }
        var gradient = new Paint.LinearGradient(new Vec2(0, 0), new Vec2(100, 50),
                List.of(new Paint.Stop(0, red.color()), new Paint.Stop(1, blue.color())));
        String paint = DocumentEdits.apply(source, List.of(new DocumentEdits.SetFill("shape", gradient, 0, false)))
                .changes().getFirst();
        assertTrue(paint.contains("#0000FF") && paint.contains("100.0") && paint.contains("50.0"), paint);
        assertTrue(paint.length() <= 1024, paint);
        var radial = new Paint.RadialGradient(new Vec2(3, 5), 27,
                List.of(new Paint.Stop(0.25, blue.color()), new Paint.Stop(1, red.color())));
        String radialSummary = DocumentEdits.apply(source, List.of(new DocumentEdits.SetFill("shape", radial, 0, false)))
                .changes().getFirst();
        for (String value : List.of("(3.0, 5.0)", "27.0", "0.25", "#0000FF")) {
            assertTrue(radialSummary.contains(value), radialSummary);
        }
        for (Geometry value : List.of(
                new Geometry.Ellipse(Animatable.of(new Vec2(17, 19))),
                new Geometry.Line(Animatable.of(new Vec2(17, 19)), Animatable.of(new Vec2(23, 29))),
                new Geometry.Polygon(17, Animatable.of(19.0)),
                new Geometry.Star(17, Animatable.of(19.0), Animatable.of(3.0)))) {
            String description = DocumentEdits.apply(source,
                    List.of(new DocumentEdits.SetGeometry("shape", value, 0, false))).changes().getFirst();
            assertTrue(description.contains("17") && description.contains("19"), description);
        }
    }

    @Test
    void settingsRejectInvalidValuesWrongKindsAndLockedAncestors() {
        var source = settingsDocument();
        for (var edit : List.<DocumentEdits.Edit>of(
                new DocumentEdits.SetDocument("x".repeat(1025), null, null, null, null, null),
                new DocumentEdits.SetDocument(null, 0.0, null, null, null, null),
                new DocumentEdits.SetDocument(null, null, 100001.0, null, null, null),
                new DocumentEdits.SetDocument(null, null, null, Double.NaN, null, null),
                new DocumentEdits.SetDocument(null, null, null, null, 241.0, null),
                new DocumentEdits.SetSlot("locked", "valid", null, null),
                new DocumentEdits.SetSlot("nested-slot", "valid", null, null),
                new DocumentEdits.SetSlot("slot", "other", null, null),
                new DocumentEdits.SetSlot("slot", "class", null, null),
                new DocumentEdits.SetSlot("slot", "1bad", null, null),
                new DocumentEdits.SetSlot("slot", null, -1.0, null),
                new DocumentEdits.SetSlot("slot", null, null, Double.POSITIVE_INFINITY),
                new DocumentEdits.SetSlot("slot", null, null, null))) {
            assertThrows(AutomationException.class, () -> DocumentEdits.apply(source, List.of(edit)), edit.toString());
        }
        assertEquals("Original", source.animation().name());
        assertArrayEquals(new byte[]{1, 2, 3}, source.assets().get("image"));
    }

    private Path document() throws Exception {
        ShapeLayer shape = new ShapeLayer(LayerBase.create("Dot", 2).withId("dot"),
                new Geometry.Ellipse(Animatable.of(new Vec2(20, 20))),
                Animatable.of(new Paint.Solid(Rgba.BLACK)), null, null);
        ShapeLayer nested = shape.withBase(shape.base().withId("nested"));
        GroupLayer locked = new GroupLayer(LayerBase.create("Locked", 2).withId("group").withLocked(true),
                List.of(nested));
        Asset asset = new Asset("image", Asset.Kind.IMAGE, "assets/image.png", "Image");
        Animation animation = Animation.create("test", 100, 100, 2).withLayers(List.of(shape, locked))
                .withAssets(List.of(asset));
        Path path = directory.resolve("test.afx");
        AnimationIO.write(new AnimationFile(animation, Map.of("image", new byte[]{1, 2, 3})), path);
        return path;
    }

    @Test
    void appliesTypedBatchWithoutMutatingSnapshotAndPreservesAssets() throws Exception {
        Path path = document();
        byte[] source = Files.readAllBytes(path);
        DocumentSnapshot base = DocumentSnapshot.read(path);
        DocumentEdits.Result result = DocumentEdits.apply(base, List.of(
                new DocumentEdits.RenameLayer("dot", "Indicator"),
                new DocumentEdits.SetValue("dot", "opacity", 0, 0.6, false),
                new DocumentEdits.SetValue("dot", "transform.position", 1, new Vec2(60, 40), true)));

        assertArrayEquals(source, Files.readAllBytes(path));
        assertEquals("Dot", Layers.find(base.file().animation(), "dot").orElseThrow().name());
        var layer = Layers.find(result.file().animation(), "dot").orElseThrow();
        assertEquals("Indicator", layer.name());
        assertEquals(0.6, LayerProperties.get(layer, "opacity").at(0));
        assertEquals(new Vec2(60, 40), LayerProperties.get(layer, "transform.position").at(1));
        assertArrayEquals(new byte[]{1, 2, 3}, result.file().assets().get("image"));
        result.file().assets().get("image")[0] = 9;
        base.file().assets().get("image")[0] = 9;
        DocumentEdits.save(result);
        assertArrayEquals(new byte[]{1, 2, 3}, AnimationIO.read(path).assets().get("image"));
        assertEquals("Indicator", Layers.find(AnimationIO.read(path).animation(), "dot").orElseThrow().name());
    }

    @Test
    void rejectsWholeBatchForLockedAncestorMissingTargetOrWrongType() throws Exception {
        Path path = document();
        byte[] before = Files.readAllBytes(path);
        DocumentSnapshot snapshot = DocumentSnapshot.read(path);
        for (DocumentEdits.Edit bad : List.of(
                new DocumentEdits.RenameLayer("nested", "No"),
                new DocumentEdits.RenameLayer("missing", "No"),
                new DocumentEdits.SetValue("dot", "opacity", 0, new Vec2(1, 2), false),
                new DocumentEdits.SetValue("dot", "fill", 0, 1.0, false),
                new DocumentEdits.SetValue("dot", "opacity", Double.NaN, 1.0, true))) {
            assertThrows(AutomationException.class, () -> DocumentEdits.apply(snapshot,
                    List.of(new DocumentEdits.RenameLayer("dot", "Changed"), bad)));
            assertEquals("Dot", Layers.find(snapshot.file().animation(), "dot").orElseThrow().name());
            assertArrayEquals(before, Files.readAllBytes(path));
        }
    }

    @Test
    void stagesSuccessiveInMemoryEditsWithoutChangingTheirInput() throws Exception {
        AnimationFile input = DocumentSnapshot.read(document()).file();
        var first = DocumentEdits.apply(input, List.of(new DocumentEdits.RenameLayer("dot", "First")));
        var second = DocumentEdits.apply(first.file(), List.of(new DocumentEdits.RenameLayer("dot", "Second")));
        assertEquals("Dot", Layers.find(input.animation(), "dot").orElseThrow().name());
        assertEquals("First", Layers.find(first.file().animation(), "dot").orElseThrow().name());
        assertEquals("Second", Layers.find(second.file().animation(), "dot").orElseThrow().name());
        assertThrows(AutomationException.class, () -> DocumentEdits.apply(second.file(),
                List.of(new DocumentEdits.RenameLayer("missing", "Invalid"))));
        assertEquals("Second", Layers.find(second.file().animation(), "dot").orElseThrow().name());
        second.file().assets().get("image")[0] = 9;
        assertArrayEquals(new byte[]{1, 2, 3}, second.file().assets().get("image"));
    }

    @Test
    void savingRejectsSourceGrowthBeyondTheBoundedSnapshotLimitWithoutOverwriting() throws Exception {
        Path source = directory.resolve("grown.json");
        Files.copy(Path.of("../docs/format/examples/pulse.json"), source);
        var snapshot = DocumentSnapshot.read(source);
        var candidate = DocumentEdits.apply(snapshot, List.of(new DocumentEdits.RenameLayer("dot", "Changed")));
        long length = 64L * 1024 * 1024 + 1;
        try (var channel = java.nio.channels.FileChannel.open(source, java.nio.file.StandardOpenOption.WRITE)) {
            channel.position(length - 1);
            channel.write(java.nio.ByteBuffer.wrap(new byte[]{37}));
        }
        var failure = assertThrows(AutomationException.class, () -> DocumentEdits.save(candidate));
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, failure.category());
        assertEquals(length, Files.size(source));
        try (var channel = java.nio.channels.FileChannel.open(source, java.nio.file.StandardOpenOption.READ)) {
            var last = java.nio.ByteBuffer.allocate(1);
            channel.read(last, length - 1);
            assertEquals(37, last.array()[0]);
        }
    }

    @Test
    void detectsSourceChangesBeforeSaving() throws Exception {
        Path path = document();
        DocumentSnapshot snapshot = DocumentSnapshot.read(path);
        var result = DocumentEdits.apply(snapshot, List.of(new DocumentEdits.RenameLayer("dot", "Changed")));
        byte[] external = "external edit".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(path, external);
        AutomationException error = assertThrows(AutomationException.class, () -> DocumentEdits.save(result));
        assertEquals(AutomationException.Category.CONFLICT, error.category());
        assertArrayEquals(external, Files.readAllBytes(path));
    }

    @Test
    void updatesImageAndVideoFieldsWithoutChangingLayerIdentityOrAnimation() throws Exception {
        Asset videoAsset = new Asset("video", Asset.Kind.VIDEO, "assets/video.mp4", "Video");
        ImageLayer image = new ImageLayer(LayerBase.create("Image", 2).withId("image"),
                "image", 20, 30);
        VideoLayer video = new VideoLayer(LayerBase.create("Video", 2).withId("video-layer"),
                "video", 40, 50, 0.25, Animatable.of(0.7), true, false);
        Animation animation = Animation.create("media", 100, 100, 2).withAssets(List.of(
                        new Asset("image", Asset.Kind.IMAGE, "assets/image.png", "Image"), videoAsset))
                .withLayers(List.of(image, video));
        AnimationFile input = new AnimationFile(animation,
                Map.of("image", new byte[]{1, 2}, "video", new byte[]{3, 4}));

        AnimationFile updated = DocumentEdits.apply(input, List.of(
                new DocumentEdits.SetImage("image", null, 80.0, 90.0),
                new DocumentEdits.SetVideo("video-layer", null, 120.0, 130.0, 1.5, false, true))).file();

        ImageLayer changedImage = (ImageLayer) Layers.find(updated.animation(), "image").orElseThrow();
        VideoLayer changedVideo = (VideoLayer) Layers.find(updated.animation(), "video-layer").orElseThrow();
        assertEquals("image", changedImage.assetId());
        assertEquals(80, changedImage.width());
        assertEquals(90, changedImage.height());
        assertEquals("video", changedVideo.assetId());
        assertEquals(120, changedVideo.width());
        assertEquals(130, changedVideo.height());
        assertEquals(1.5, changedVideo.clipOffset());
        assertEquals(Animatable.of(0.7), changedVideo.volume());
        assertFalse(changedVideo.loop());
        assertTrue(changedVideo.muted());
        assertArrayEquals(new byte[]{1, 2}, updated.assets().get("image"));
        assertArrayEquals(new byte[]{3, 4}, updated.assets().get("video"));
    }

    @Test
    void rejectsWrongKindMediaAndInvalidVideoFields() {
        Asset imageAsset = new Asset("image", Asset.Kind.IMAGE, "assets/image.png", "Image");
        VideoLayer video = new VideoLayer(LayerBase.create("Video", 2).withId("video-layer"),
                "video", 40, 50, 0, Animatable.of(1.0), false, false);
        AnimationFile file = new AnimationFile(Animation.create("media", 100, 100, 2)
                .withAssets(List.of(imageAsset)).withLayers(List.of(video)),
                Map.of("image", new byte[]{1}));

        assertThrows(AutomationException.class, () -> DocumentEdits.apply(file,
                List.of(new DocumentEdits.SetVideo("video-layer", "image", null, null, null, null, null))));
        assertThrows(AutomationException.class, () -> DocumentEdits.apply(file,
                List.of(new DocumentEdits.SetVideo("video-layer", null, null, null, -1.0, null, null))));
    }

    @Test
    void rejectsOversizedBaseBeforeCopyingOrSerializingIt() {
        AnimationFile oversized = new AnimationFile(
                Animation.create("x".repeat((int) (NativeModelBudget.MAX_MODEL_BYTES / 3) + 1), 100, 100, 2),
                Map.of());

        AutomationException error = assertThrows(AutomationException.class, () ->
                DocumentEdits.apply(oversized, List.of(new DocumentEdits.RenameLayer("missing", "No"))));

        assertEquals(AutomationException.Category.RESOURCE_LIMIT, error.category());
    }

    @Test
    void rejectsProceduralExpansionBeforeConvertToPathAllocatesVertices() {
        ShapeLayer polygon = new ShapeLayer(LayerBase.create("Polygon", 2).withId("polygon"),
                new Geometry.Polygon(Integer.MAX_VALUE, Animatable.of(20.0)),
                Animatable.of(new Paint.Solid(Rgba.BLACK)), null, null);
        AnimationFile input = new AnimationFile(Animation.create("geometry", 100, 100, 2)
                .withLayers(List.of(polygon)), Map.of());

        AutomationException error = assertThrows(AutomationException.class, () ->
                DocumentEdits.apply(input, List.of(new DocumentEdits.ConvertToPath(List.of("polygon"), 0))));

        assertEquals(AutomationException.Category.RESOURCE_LIMIT, error.category());
        assertInstanceOf(Geometry.Polygon.class, ((ShapeLayer) Layers.find(input.animation(), "polygon").orElseThrow())
                .geometry());
    }
}
