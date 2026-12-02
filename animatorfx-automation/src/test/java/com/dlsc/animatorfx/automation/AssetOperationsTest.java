package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.AudioLayer;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.GroupLayer;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.TextLayer;
import com.dlsc.animatorfx.model.io.AnimationFile;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AssetOperationsTest {

    @Test
    void addsAndRemovesAssetWithoutChangingUnrelatedBytes() throws Exception {
        Asset existing = new Asset("old", Asset.Kind.AUDIO, "assets/old.wav", "Old");
        AnimationFile source = new AnimationFile(Animation.create("assets", 100, 100, 2)
                .withAssets(List.of(existing)), Map.of("old", new byte[]{1, 2, 3}));
        Asset added = new Asset("new", Asset.Kind.FONT, "assets/new.ttf", "New");

        AnimationFile withAsset = AssetOperations.add(source, added, new byte[]{4, 5});
        AnimationFile removed = AssetOperations.remove(withAsset, "new");

        assertEquals(List.of(existing, added), withAsset.animation().assets());
        assertArrayEquals(new byte[]{1, 2, 3}, withAsset.assets().get("old"));
        assertArrayEquals(new byte[]{4, 5}, withAsset.assets().get("new"));
        assertEquals(List.of(existing), removed.animation().assets());
        assertEquals(List.of("old"), removed.assets().keySet().stream().toList());
        assertArrayEquals(new byte[]{1, 2, 3}, removed.assets().get("old"));
        assertEquals(List.of(existing), source.animation().assets());
    }

    @Test
    void refusesToRemoveAssetsReferencedByNestedLayersTextOrCues() {
        Asset audio = new Asset("audio", Asset.Kind.AUDIO, "assets/audio.wav", "Audio");
        AudioLayer nestedAudio = AudioLayer.create("Audio", "audio", 0, 2);
        GroupLayer group = new GroupLayer(LayerBase.create("Group", 2), List.of(nestedAudio));
        AnimationFile source = new AnimationFile(Animation.create("assets", 100, 100, 2)
                .withAssets(List.of(audio)).withLayers(List.of(group)), Map.of("audio", new byte[]{1}));

        AutomationException error = assertThrows(AutomationException.class, () ->
                AssetOperations.remove(source, "audio"));

        assertEquals(AutomationException.Category.INVALID_INPUT, error.category());
        assertEquals(List.of(audio), source.animation().assets());
    }

    @Test
    void refusesMissingAssetsAndDuplicateIDs() {
        Asset image = new Asset("image", Asset.Kind.IMAGE, "assets/image.png", "Image");
        AnimationFile source = new AnimationFile(Animation.create("assets", 100, 100, 2)
                .withAssets(List.of(image)), Map.of("image", new byte[]{1}));

        assertThrows(AutomationException.class, () -> AssetOperations.remove(source, "missing"));
        assertThrows(AutomationException.class, () -> AssetOperations.add(source, image, new byte[]{1}));
    }
}
