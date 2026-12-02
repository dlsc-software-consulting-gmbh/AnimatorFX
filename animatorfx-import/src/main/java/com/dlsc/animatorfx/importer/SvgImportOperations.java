package com.dlsc.animatorfx.importer;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.AudioLayer;
import com.dlsc.animatorfx.model.GroupLayer;
import com.dlsc.animatorfx.model.ImageLayer;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.Mask;
import com.dlsc.animatorfx.model.TextLayer;
import com.dlsc.animatorfx.model.VideoLayer;
import com.dlsc.animatorfx.model.io.AnimationFile;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Shared SVG placement semantics used by the editor and MCP proposal staging. */
public final class SvgImportOperations {
    private static final int MAX_LAYERS = 100_000;
    private static final int MAX_DEPTH = 256;

    private SvgImportOperations() {
    }

    public static Result addTo(AnimationFile destination, AnimationFile imported) {
        if (destination == null || imported == null) throw new IllegalArgumentException("Documents are required");
        List<Layer> sourceLayers = boundedLayers(imported.animation());
        List<Layer> destinationLayers = boundedLayers(destination.animation());
        Map<String, String> layerIds = uniqueLayerIds(sourceLayers, destinationLayers);
        Map<String, String> assetIds = uniqueAssetIds(destination.animation(), imported.animation());

        List<Asset> assets = new ArrayList<>(destination.animation().assets());
        Map<String, byte[]> bytes = copy(destination.assets());
        for (Asset asset : imported.animation().assets()) {
            String id = assetIds.get(asset.id());
            String path = id.equals(asset.id()) ? asset.path() : uniquePath(asset.path(), id);
            assets.add(new Asset(id, asset.kind(), path, asset.name()));
            byte[] content = imported.assets().get(asset.id());
            if (content == null) throw new IllegalArgumentException("Imported asset has no content");
            bytes.put(id, content.clone());
        }

        List<Layer> children = imported.animation().layers().stream()
                .map(layer -> lasting(remap(layer, layerIds, assetIds), destination.animation().duration()))
                .toList();
        String groupName = imported.animation().name();
        GroupLayer group = new GroupLayer(LayerBase.create(groupName, destination.animation().duration()), children);
        List<Layer> layers = new ArrayList<>(destination.animation().layers());
        layers.add(group);
        Animation animation = destination.animation().withAssets(assets).withLayers(layers);
        return new Result(new AnimationFile(animation, bytes), group.id());
    }

    private static List<Layer> boundedLayers(Animation animation) {
        ArrayDeque<DepthLayer> pending = new ArrayDeque<>();
        for (Layer layer : animation.layers()) pending.push(new DepthLayer(layer, 1));
        List<Layer> layers = new ArrayList<>();
        while (!pending.isEmpty()) {
            DepthLayer current = pending.pop();
            if (current.depth() > MAX_DEPTH || layers.size() >= MAX_LAYERS) {
                throw new IllegalArgumentException("SVG layer tree exceeds import limits");
            }
            layers.add(current.layer());
            if (current.layer() instanceof GroupLayer group) {
                for (Layer child : group.children()) pending.push(new DepthLayer(child, current.depth() + 1));
            }
        }
        return layers;
    }

    private static Map<String, String> uniqueLayerIds(List<Layer> source, List<Layer> existing) {
        Set<String> used = new HashSet<>();
        existing.forEach(layer -> used.add(layer.id()));
        Map<String, String> result = new HashMap<>();
        for (Layer layer : source) {
            if (result.containsKey(layer.id())) throw new IllegalArgumentException("Duplicate imported layer ID");
            String id = layer.id();
            if (!used.add(id)) {
                do id = UUID.randomUUID().toString(); while (!used.add(id));
            }
            result.put(layer.id(), id);
        }
        return result;
    }

    private static Map<String, String> uniqueAssetIds(Animation destination, Animation imported) {
        Set<String> usedIds = new HashSet<>();
        Set<String> usedPaths = new HashSet<>();
        destination.assets().forEach(asset -> {
            usedIds.add(asset.id());
            usedPaths.add(asset.path());
        });
        Map<String, String> result = new HashMap<>();
        for (Asset asset : imported.assets()) {
            if (result.containsKey(asset.id())) throw new IllegalArgumentException("Duplicate imported asset ID");
            String id = asset.id();
            if (usedIds.contains(id) || usedPaths.contains(asset.path())) {
                do id = UUID.randomUUID().toString(); while (usedIds.contains(id));
            }
            usedIds.add(id);
            usedPaths.add(id.equals(asset.id()) ? asset.path() : uniquePath(asset.path(), id));
            result.put(asset.id(), id);
        }
        return result;
    }

    private static String uniquePath(String original, String id) {
        int dot = original.lastIndexOf('.');
        String extension = dot >= 0 ? original.substring(dot) : "";
        return "assets/" + id + extension;
    }

    private static Layer remap(Layer layer, Map<String, String> layerIds, Map<String, String> assetIds) {
        LayerBase base = layer.base().withId(layerIds.get(layer.id()));
        Mask mask = base.mask();
        if (mask != null) base = base.withMask(new Mask(
                layerIds.getOrDefault(mask.layerId(), mask.layerId()), mask.mode()));
        Layer mapped = layer.withBase(base);
        if (mapped instanceof GroupLayer group) {
            mapped = group.withChildren(group.children().stream().map(child -> remap(child, layerIds, assetIds)).toList());
        } else if (mapped instanceof ImageLayer image) {
            mapped = image.withAssetId(assetIds.getOrDefault(image.assetId(), image.assetId()));
        } else if (mapped instanceof VideoLayer video) {
            mapped = video.withAssetId(assetIds.getOrDefault(video.assetId(), video.assetId()));
        } else if (mapped instanceof AudioLayer audio) {
            mapped = audio.withAssetId(assetIds.getOrDefault(audio.assetId(), audio.assetId()));
        } else if (mapped instanceof TextLayer text && text.fontAssetId() != null) {
            mapped = text.withFontAssetId(assetIds.getOrDefault(text.fontAssetId(), text.fontAssetId()));
        }
        return mapped;
    }

    private static Layer lasting(Layer layer, double duration) {
        Layer result = layer.withBase(layer.base().withInPoint(0).withOutPoint(duration));
        if (result instanceof GroupLayer group) {
            return group.withChildren(group.children().stream().map(child -> lasting(child, duration)).toList());
        }
        return result;
    }

    private static Map<String, byte[]> copy(Map<String, byte[]> source) {
        Map<String, byte[]> result = new LinkedHashMap<>();
        source.forEach((id, content) -> result.put(id, content.clone()));
        return result;
    }

    public record Result(AnimationFile file, String groupId) {
    }

    private record DepthLayer(Layer layer, int depth) {
    }
}
