package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.Geometry;
import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.Paint;
import com.dlsc.animatorfx.model.Rgba;
import com.dlsc.animatorfx.model.ShapeLayer;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.io.AnimationFile;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NativeModelBudgetTest {

    @Test
    void accountsDocumentStructureAndAssetBytesWithoutSerializingTheModel() throws Exception {
        AnimationFile small = new AnimationFile(Animation.create("small", 100, 100, 2)
                .withAssets(List.of(new Asset("image", Asset.Kind.IMAGE, "assets/image.png", "Image"))),
                Map.of("image", new byte[]{1, 2, 3}));

        NativeModelBudget.Accounting accounting = NativeModelBudget.check(small);

        assertEquals(3, accounting.assetBytes());
        assertTrue(accounting.modelBytes() > 0);
        assertEquals(accounting.modelBytes() + accounting.assetBytes(), accounting.totalBytes());
    }

    @Test
    void rejectsOversizedResultingNativeModelsBeforeSerialization() {
        Animation tooLarge = Animation.create("x".repeat((int) NativeModelBudget.MAX_MODEL_BYTES + 1),
                100, 100, 2);

        AutomationException error = assertThrows(AutomationException.class, () ->
                NativeModelBudget.check(new AnimationFile(tooLarge, Map.of())));

        assertEquals(AutomationException.Category.RESOURCE_LIMIT, error.category());
    }

    @Test
    void boundsAssetSizeAndRequiresExactAssetSet() {
        Asset image = new Asset("image", Asset.Kind.IMAGE, "assets/image.png", "Image");
        Animation animation = Animation.create("assets", 100, 100, 2).withAssets(List.of(image));

        assertThrows(AutomationException.class, () -> NativeModelBudget.check(new AnimationFile(animation, Map.of())));
        assertThrows(AutomationException.class, () -> NativeModelBudget.check(new AnimationFile(animation,
                Map.of("image", new byte[(int) NativeModelBudget.MAX_ASSET_BYTES + 1]))));
    }

    @Test
    void boundsProceduralPolygonExpansionBeforeConversion() {
        ShapeLayer polygon = new ShapeLayer(LayerBase.create("Polygon", 2),
                new Geometry.Polygon((int) NativeModelBudget.MAX_EXPANDED_VERTICES + 1, Animatable.of(10.0)),
                Animatable.of(new Paint.Solid(Rgba.BLACK)), null, null);
        Animation animation = Animation.create("polygon", 100, 100, 2).withLayers(List.of(polygon));

        AutomationException error = assertThrows(AutomationException.class, () ->
                NativeModelBudget.check(animation));

        assertEquals(AutomationException.Category.RESOURCE_LIMIT, error.category());
    }
}
