package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animatable;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.ImageLayer;
import com.dlsc.animatorfx.model.LayerBase;
import com.dlsc.animatorfx.model.VideoLayer;
import com.dlsc.animatorfx.model.io.AnimationFile;
import com.dlsc.animatorfx.model.io.AnimationIO;
import com.dlsc.animatorfx.model.io.AnimationJson;
import com.dlsc.animatorfx.model.io.Json;
import javafx.application.Platform;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class FrameRendererTest {

    @Test
    void interruptedQueuedFxWorkDoesNotRunLater() throws Exception {
        AnimationFile pulse = AnimationIO.read(Path.of("../docs/format/examples/pulse.json"));
        FrameRenderer.render(pulse, 0, 60);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var performed = new AtomicBoolean();
        var failure = new AtomicReference<Throwable>();
        try (var session = FrameRenderer.openSession()) {
            Platform.runLater(() -> {
                entered.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                Thread worker = Thread.ofVirtual().start(() -> {
                    Thread.currentThread().interrupt();
                    try {
                        session.callOnFxThread(() -> {
                            performed.set(true);
                            return null;
                        });
                        failure.set(new AssertionError("Expected interrupted FX call"));
                    } catch (AutomationException e) {
                        if (e.category() != AutomationException.Category.IO || !Thread.currentThread().isInterrupted()) {
                            failure.set(e);
                        }
                    }
                });
                worker.join(5000);
                assertFalse(worker.isAlive());
                assertNull(failure.get());
            } finally {
                release.countDown();
            }
            var drained = new CompletableFuture<Void>();
            Platform.runLater(() -> drained.complete(null));
            drained.get(5, TimeUnit.SECONDS);
            assertFalse(performed.get(), "An interrupted request still performed its queued FX operation");
        }
    }

    @Test
    void boundsExpandedImageMetadataAcrossAllReferencedAssets() throws Exception {
        byte[] png = ImagePreflightTest.pngWithCompressedMetadata(900000);
        var assets = new ArrayList<Asset>();
        var layers = new ArrayList<com.dlsc.animatorfx.model.Layer>();
        var bytes = new HashMap<String, byte[]>();
        for (int i = 0; i < 5; i++) {
            String id = "image" + i;
            assets.add(new Asset(id, Asset.Kind.IMAGE, "assets/" + id + ".png", id));
            layers.add(new ImageLayer(LayerBase.create(id, 1), id, 100, 100));
            bytes.put(id, png);
        }
        Animation animation = Animation.create("metadata", 100, 100, 1).withAssets(assets).withLayers(layers);
        AutomationException error = assertThrows(AutomationException.class,
                () -> FrameRenderer.render(new AnimationFile(animation, bytes), 0, 60));
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, error.category());
    }

    @Test
    void lastManagedLeaseLetsAStandaloneProcessExitWithoutStoppingEarlierLeases() throws Exception {
        String classpath = String.join(File.pathSeparator,
                Path.of(FrameRenderer.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString(),
                System.getProperty("java.class.path", ""), System.getProperty("jdk.module.path", ""),
                System.getProperty("surefire.test.class.path", ""));
        Path probe = Path.of(getClass().getResource("/render/ManagedRenderProbe.java").toURI());
        var process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dglass.platform=Monocle", "-Dmonocle.platform=Headless", "-Dprism.order=sw",
                "-Djava.awt.headless=true", "--enable-native-access=ALL-UNNAMED",
                "--class-path", classpath, probe.toString()).inheritIO().start();
        try {
            assertTrue(process.waitFor(15, TimeUnit.SECONDS), "Managed renderer left its owned JavaFX toolkit running");
            assertEquals(0, process.exitValue());
        } finally {
            process.destroyForcibly();
            process.waitFor(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void boundsPngOutputWhileEncoding() throws Exception {
        AnimationFile pulse = AnimationIO.read(Path.of("../docs/format/examples/pulse.json"));
        AutomationException error = assertThrows(AutomationException.class,
                () -> FrameRenderer.render(pulse, 0, 60, 64));
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, error.category());
        assertTrue(FrameRenderer.render(pulse, 0, 60, 64 * 1024).length > 64);
    }

    @Test
    void closingManagedRenderingDoesNotStopAnExistingToolkitOwner() throws Exception {
        AnimationFile pulse = AnimationIO.read(Path.of("../docs/format/examples/pulse.json"));
        FrameRenderer.render(pulse, 0, 60);
        var session = FrameRenderer.openSession();
        assertTrue(session.render(pulse, 0, 60, 64 * 1024).length > 0);
        session.close();
        session.close();
        assertTrue(FrameRenderer.render(pulse, 0, 60).length > 0);
        AutomationException closed = assertThrows(AutomationException.class,
                () -> session.render(pulse, 0, 60, 64 * 1024));
        assertEquals(AutomationException.Category.INVALID_INPUT, closed.category());
    }

    @Test
    void checksTheEntireDecodedImageBudgetBeforeDecodingAnyPixels() throws Exception {
        byte[] header = ImagePreflightTest.pngHeader(3072, 3072);
        Animation animation = Animation.create("images", 100, 100, 1)
                .withAssets(List.of(new Asset("a", Asset.Kind.IMAGE, "assets/a.png", "a"),
                        new Asset("b", Asset.Kind.IMAGE, "assets/b.png", "b")))
                .withLayers(List.of(new ImageLayer(LayerBase.create("a", 1), "a", 100, 100),
                        new ImageLayer(LayerBase.create("b", 1), "b", 100, 100)));
        var file = new AnimationFile(animation, Map.of("a", header, "b", header));
        AutomationException error = assertThrows(AutomationException.class, () -> FrameRenderer.render(file, 0, 60));
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, error.category());
    }

    @Test
    void rendersDifferentBoundedPngFrames() throws Exception {
        AnimationFile pulse = AnimationIO.read(Path.of("../docs/format/examples/pulse.json"));
        byte[] first = FrameRenderer.render(pulse, 0, 60);
        byte[] second = FrameRenderer.render(pulse, 0.5, 60);
        var image = ImageIO.read(new ByteArrayInputStream(first));
        assertEquals(60, image.getWidth());
        assertEquals(60, image.getHeight());
        assertFalse(Arrays.equals(first, second));
    }

    @Test
    void rejectsInvalidTimeSizeAndVideo() throws Exception {
        AnimationFile pulse = AnimationIO.read(Path.of("../docs/format/examples/pulse.json"));
        assertThrows(AutomationException.class, () -> FrameRenderer.render(pulse, Double.NaN, 60));
        assertThrows(AutomationException.class, () -> FrameRenderer.render(pulse, 2, 60));
        assertThrows(AutomationException.class, () -> FrameRenderer.render(pulse, 0, 0));
        assertThrows(AutomationException.class, () -> FrameRenderer.render(pulse, 0, 2049));
        Animation video = Animation.create("video", 100, 100, 1).withLayers(List.of(
                new VideoLayer(LayerBase.create("video", 1), "v", 100, 100, 0, Animatable.of(1.0), false, false)));
        AutomationException error = assertThrows(AutomationException.class,
                () -> FrameRenderer.render(new AnimationFile(video, Map.of()), 0, 60));
        assertEquals(AutomationException.Category.UNSUPPORTED, error.category());
    }

    @Test
    void acceptsSystemFontAndRejectsAnUnavailableFont() throws Exception {
        String text = """
                {"formatVersion":4,"width":100,"height":100,"duration":1,
                 "layers":[{"type":"text","text":"Hello","fontFamily":"%s"}]}
                """;
        Animation system = AnimationJson.fromJson(Json.parse(text.formatted("System")));
        assertTrue(FrameRenderer.render(new AnimationFile(system, Map.of()), 0, 100).length > 0);
        Animation missing = AnimationJson.fromJson(Json.parse(text.formatted("AnimatorFX Unavailable Font 12345")));
        AutomationException error = assertThrows(AutomationException.class,
                () -> FrameRenderer.render(new AnimationFile(missing, Map.of()), 0, 100));
        assertEquals(AutomationException.Category.UNSUPPORTED, error.category());
    }
}
