package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.AudioLayer;
import com.dlsc.animatorfx.model.ImageLayer;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.SoundCue;
import com.dlsc.animatorfx.model.TextLayer;
import com.dlsc.animatorfx.model.VideoLayer;
import com.dlsc.animatorfx.model.io.AnimationFile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Pure staged asset operations that retain every unrelated asset byte. */
public final class AssetOperations {

    private AssetOperations() {
    }

    public static AnimationFile add(AnimationFile before, Asset asset, byte[] bytes) throws AutomationException {
        Objects.requireNonNull(before, "before");
        Objects.requireNonNull(asset, "asset");
        Objects.requireNonNull(bytes, "bytes");
        NativeModelBudget.check(before);
        if (asset.id().isBlank() || asset.path().isBlank() || asset.name().isBlank()) {
            throw invalid("Asset ID, path and name must be nonempty");
        }
        if (bytes.length > NativeModelBudget.MAX_ASSET_BYTES) {
            throw limited("An asset exceeds 32 MiB");
        }
        var oldAssets = before.animation().assets();
        if (oldAssets.stream().anyMatch(existing -> existing.id().equals(asset.id()))) {
            throw invalid("Asset ID already exists");
        }
        if (oldAssets.stream().anyMatch(existing -> existing.path().equals(asset.path()))) {
            throw invalid("Asset path already exists");
        }
        List<Asset> metadata = new ArrayList<>(oldAssets);
        metadata.add(asset);
        Map<String, byte[]> contents = new LinkedHashMap<>(before.assets());
        contents.put(asset.id(), bytes);
        AnimationFile unchecked = new AnimationFile(before.animation().withAssets(metadata), contents);
        NativeModelBudget.check(unchecked);
        return copy(unchecked);
    }

    public static AnimationFile remove(AnimationFile before, String assetId) throws AutomationException {
        Objects.requireNonNull(before, "before");
        NativeModelBudget.check(before);
        Asset asset = before.animation().assets().stream().filter(value -> value.id().equals(assetId)).findFirst()
                .orElseThrow(() -> invalid("Unknown asset"));
        if (usageCount(before.animation(), assetId) > 0) {
            throw invalid("Asset is referenced by a layer, text font or sound cue");
        }

        List<Asset> metadata = before.animation().assets().stream().filter(value -> !value.id().equals(asset.id())).toList();
        Map<String, byte[]> contents = new LinkedHashMap<>(before.assets());
        contents.remove(assetId);
        AnimationFile unchecked = new AnimationFile(before.animation().withAssets(metadata), contents);
        NativeModelBudget.check(unchecked);
        return copy(unchecked);
    }

    public static int usageCount(com.dlsc.animatorfx.model.Animation animation, String assetId) {
        int count = 0;
        for (var layer : Layers.flatten(animation)) {
            if (layer instanceof ImageLayer image && image.assetId().equals(assetId)
                    || layer instanceof VideoLayer video && video.assetId().equals(assetId)
                    || layer instanceof AudioLayer audio && audio.assetId().equals(assetId)
                    || layer instanceof TextLayer text && assetId.equals(text.fontAssetId())) {
                count++;
            }
        }
        count += (int) animation.cues().stream().map(SoundCue::assetId).filter(assetId::equals).count();
        return count;
    }

    private static AnimationFile copy(AnimationFile file) {
        Map<String, byte[]> assets = new LinkedHashMap<>();
        file.assets().forEach((id, bytes) -> assets.put(id, bytes.clone()));
        return new AnimationFile(file.animation(), assets);
    }

    private static AutomationException invalid(String message) {
        return new AutomationException(AutomationException.Category.INVALID_INPUT, message);
    }

    private static AutomationException limited(String message) {
        return new AutomationException(AutomationException.Category.RESOURCE_LIMIT, message);
    }
}
