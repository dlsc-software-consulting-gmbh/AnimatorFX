package com.dlsc.animatorfx.importer;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.GroupLayer;
import com.dlsc.animatorfx.model.ImageLayer;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.ShapeLayer;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.Rgba;
import com.dlsc.animatorfx.model.io.AnimationFile;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SvgImportOperationsTest {

    @Test
    void addsDurationWideGroupAndRemapsCollidingLayerAndAssetIds() throws Exception {
        Asset targetAsset = new Asset("same-asset", Asset.Kind.IMAGE, "assets/existing.png", "Existing");
        ShapeLayer targetLayer = new ShapeLayer(LayerBase.create("Existing", 9).withId("same-layer"),
                new Geometry.Ellipse(Animatable.of(new com.dlsc.animatorfx.model.Vec2(10, 10))),
                Animatable.of(new Paint.Solid(Rgba.BLACK)), null, null);
        AnimationFile target = new AnimationFile(Animation.create("target", 200, 100, 9)
                .withAssets(List.of(targetAsset)).withLayers(List.of(targetLayer)),
                Map.of("same-asset", new byte[]{1, 2}));

        Asset importedAsset = new Asset("same-asset", Asset.Kind.IMAGE, "assets/import.png", "Imported");
        ImageLayer nested = new ImageLayer(LayerBase.create("Picture", 3).withId("same-layer"),
                "same-asset", 30, 40);
        GroupLayer sourceGroup = new GroupLayer(LayerBase.create("Nested", 3).withId("nested"),
                List.of(nested));
        AnimationFile imported = new AnimationFile(Animation.create("Imported SVG", 80, 60, 3)
                .withAssets(List.of(importedAsset)).withLayers(List.of(sourceGroup)),
                Map.of("same-asset", new byte[]{3, 4}));

        SvgImportOperations.Result result = SvgImportOperations.addTo(target, imported);

        GroupLayer added = (GroupLayer) result.file().animation().layers().get(1);
        assertEquals("Imported SVG", added.name());
        assertEquals(0, added.base().inPoint());
        assertEquals(9, added.base().outPoint());
        GroupLayer nestedGroup = (GroupLayer) added.children().getFirst();
        assertEquals(9, nestedGroup.base().outPoint());
        ImageLayer image = (ImageLayer) nestedGroup.children().getFirst();
        assertNotEquals("same-layer", image.id());
        assertEquals(9, image.base().outPoint());
        assertNotEquals("same-asset", image.assetId());
        assertArrayEquals(new byte[]{1, 2}, result.file().assets().get("same-asset"));
        assertArrayEquals(new byte[]{3, 4}, result.file().assets().get(image.assetId()));
        assertEquals(result.groupId(), added.id());
        assertEquals("same-layer", Layers.find(target.animation(), "same-layer").orElseThrow().id());
    }

    @Test
    void preservesImportedIdsWhenThereIsNoCollision() throws Exception {
        ShapeLayer shape = new ShapeLayer(LayerBase.create("Shape", 3).withId("shape"),
                new Geometry.Ellipse(Animatable.of(new com.dlsc.animatorfx.model.Vec2(10, 10))),
                Animatable.of(new Paint.Solid(Rgba.BLACK)), null, null);
        AnimationFile target = new AnimationFile(Animation.create("target", 100, 100, 5), Map.of());
        AnimationFile imported = new AnimationFile(Animation.create("source", 100, 100, 3)
                .withLayers(List.of(shape)), Map.of());

        GroupLayer added = (GroupLayer) SvgImportOperations.addTo(target, imported).file().animation().layers().getFirst();

        assertEquals("shape", added.children().getFirst().id());
    }
}
