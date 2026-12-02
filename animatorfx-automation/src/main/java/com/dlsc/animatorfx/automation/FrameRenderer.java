package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.ImageLayer;
import com.dlsc.animatorfx.model.Layer;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.TextLayer;
import com.dlsc.animatorfx.model.VideoLayer;
import com.dlsc.animatorfx.model.io.AnimationFile;
import com.dlsc.animatorfx.player.Evaluator;
import com.dlsc.animatorfx.player.render.Renderer;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.transform.Scale;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Bounded rendering using the player on the JavaFX application thread. */
public final class FrameRenderer {

    private static boolean started;
    private static boolean ownsToolkit;
    private static boolean externalUse;
    private static boolean stopped;
    private static int sessions;
    private static final int MAX_PNG_BYTES = 20 * 1024 * 1024;

    private FrameRenderer() {
    }

    public static byte[] render(AnimationFile file, double time, int maxSize) throws AutomationException {
        return render(file, time, maxSize, MAX_PNG_BYTES);
    }

    public static byte[] render(AnimationFile file, double time, int maxSize, int maximumPngBytes) throws AutomationException {
        return render(file, time, maxSize, maximumPngBytes, null);
    }

    private static byte[] render(AnimationFile file, double time, int maxSize, int maximumPngBytes, Session session)
            throws AutomationException {
        Animation animation = file.animation();
        if (!Double.isFinite(time) || time < 0 || time > animation.duration()
                || !Double.isFinite(animation.duration()) || animation.duration() < 0
                || !Double.isFinite(animation.width()) || animation.width() <= 0
                || !Double.isFinite(animation.height()) || animation.height() <= 0
                || maxSize < 1 || maxSize > 2048 || maximumPngBytes < 1 || maximumPngBytes > MAX_PNG_BYTES) {
            throw new AutomationException(AutomationException.Category.INVALID_INPUT, "Invalid frame time or dimensions");
        }
        RenderBudget.check(animation);
        if (Layers.flatten(animation).stream().anyMatch(VideoLayer.class::isInstance)) {
            throw new AutomationException(AutomationException.Category.UNSUPPORTED, "Rendering video layers is unsupported");
        }
        validateImageHeaders(file);
        return callOnFxThread(session, () -> renderOnFxThread(file, time, maxSize, maximumPngBytes));
    }

    private static <T> T callOnFxThread(Session session, Callable<T> operation) throws AutomationException {
        FutureTask<T> task = null;
        try {
            startToolkit(session);
            if (Platform.isFxApplicationThread()) {
                return operation.call();
            }
            task = new FutureTask<>(operation);
            Platform.runLater(task);
            return task.get(30, TimeUnit.SECONDS);
        } catch (AutomationException e) {
            throw e;
        } catch (ExecutionException e) {
            if (e.getCause() instanceof AutomationException error) throw error;
            throw new AutomationException(AutomationException.Category.IO, "JavaFX operation failed", null, e.getCause());
        } catch (InterruptedException e) {
            if (task != null) task.cancel(false);
            Thread.currentThread().interrupt();
            throw new AutomationException(AutomationException.Category.IO, "Rendering interrupted", null, e);
        } catch (TimeoutException e) {
            if (task != null) task.cancel(false);
            throw new AutomationException(AutomationException.Category.IO, "JavaFX operation timed out", null, e);
        } catch (RuntimeException | LinkageError e) {
            throw new AutomationException(AutomationException.Category.IO, "JavaFX rendering is unavailable", null, e);
        } catch (Exception e) {
            throw new AutomationException(AutomationException.Category.IO, "JavaFX operation failed", null, e);
        }
    }

    private static synchronized void startToolkit(Session session) throws AutomationException {
        if (session != null && session.closed) {
            throw new AutomationException(AutomationException.Category.INVALID_INPUT, "Rendering session is closed");
        }
        if (stopped) throw unsupported("The owned JavaFX toolkit has already shut down");
        if (session == null) externalUse = true;
        if (!started) {
            try {
                Platform.startup(() -> Platform.setImplicitExit(false));
                ownsToolkit = true;
            } catch (IllegalStateException alreadyRunning) {
                // The editor or another embedding application owns the toolkit.
            }
            started = true;
        }
    }

    /** A managed server lease; the last lease closes only a toolkit initialized for managed rendering. */
    public static synchronized Session openSession() {
        sessions++;
        return new Session();
    }

    /** Releases standalone utility ownership without stopping an embedding application's toolkit. */
    public static synchronized void shutdownToolkitIfOwned() {
        externalUse = false;
        if (sessions == 0) stopOwnedToolkit();
    }

    private static void stopOwnedToolkit() {
        if (ownsToolkit) {
            ownsToolkit = false;
            stopped = true;
            Platform.exit();
        }
    }

    public static final class Session implements AutoCloseable {
        private boolean closed;

        private Session() {
        }

        public byte[] render(AnimationFile file, double time, int maxSize, int maximumPngBytes) throws AutomationException {
            return FrameRenderer.render(file, time, maxSize, maximumPngBytes, this);
        }

        /** Runs confined imports on the same managed toolkit without rendering or returning image bytes. */
        public <T> T callOnFxThread(Callable<T> operation) throws AutomationException {
            return FrameRenderer.callOnFxThread(this, operation);
        }

        @Override
        public void close() {
            synchronized (FrameRenderer.class) {
                if (!closed) {
                    closed = true;
                    sessions--;
                    if (sessions == 0 && !externalUse) stopOwnedToolkit();
                }
            }
        }
    }

    private static byte[] renderOnFxThread(AnimationFile file, double time, int maxSize, int maximumPngBytes)
            throws AutomationException {
        validateAssets(file);
        Animation animation = file.animation();
        double scale = Math.min(1, maxSize / Math.max(animation.width(), animation.height()));
        int width = Math.max(1, (int) Math.ceil(animation.width() * scale));
        int height = Math.max(1, (int) Math.ceil(animation.height() * scale));
        Renderer renderer = new Renderer();
        try {
            renderer.setDocument(file);
            renderer.apply(Evaluator.sample(animation, time));
            SnapshotParameters parameters = new SnapshotParameters();
            parameters.setFill(Color.TRANSPARENT);
            parameters.setTransform(new Scale(scale, scale));
            parameters.setViewport(new Rectangle2D(0, 0, width, height));
            Image image = renderer.getRoot().snapshot(parameters, null);
            int[] pixels = new int[width * height];
            image.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
            BufferedImage buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            buffered.setRGB(0, 0, width, height, pixels, 0, width);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (var png = new BoundedPngOutput(out, maximumPngBytes)) {
                if (!ImageIO.write(buffered, "png", png)) throw new IllegalStateException("PNG encoder unavailable");
            }
            return out.toByteArray();
        } catch (Exception | LinkageError e) {
            for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                if (cause instanceof PngLimitException) {
                    throw new AutomationException(AutomationException.Category.RESOURCE_LIMIT,
                            "Rendered PNG exceeds the configured byte limit", null, e);
                }
            }
            throw new AutomationException(AutomationException.Category.IO, "Rendering failed", null, e);
        } finally {
            renderer.dispose();
        }
    }

    private static void validateAssets(AnimationFile file) throws AutomationException {
        var checkedImages = new HashSet<String>();
        for (Layer layer : Layers.flatten(file.animation())) {
            if (layer instanceof ImageLayer image && checkedImages.add(image.assetId())) {
                byte[] bytes = file.assets().get(image.assetId());
                if (bytes == null || new Image(new ByteArrayInputStream(bytes)).isError()) {
                    throw unsupported("Image asset cannot be decoded: " + image.assetId());
                }
            } else if (layer instanceof TextLayer text) {
                if (text.fontAssetId() != null) {
                    byte[] bytes = file.assets().get(text.fontAssetId());
                    if (bytes == null || Font.loadFont(new ByteArrayInputStream(bytes), 12) == null) {
                        throw unsupported("Font asset cannot be decoded: " + text.fontAssetId());
                    }
                } else if (Font.getFamilies().stream().noneMatch(f -> f.equalsIgnoreCase(text.fontFamily()))) {
                    throw unsupported("Font family is unavailable: " + text.fontFamily());
                }
            }
        }
    }

    private static void validateImageHeaders(AnimationFile file) throws AutomationException {
        var checked = new HashSet<String>();
        long pixels = 0;
        long metadata = 0;
        for (Layer layer : Layers.flatten(file.animation())) {
            if (layer instanceof ImageLayer image && checked.add(image.assetId())) {
                var size = ImagePreflight.check(file.assets().get(image.assetId()));
                pixels += size.pixels();
                metadata += size.metadataBytes();
                if (pixels > ImagePreflight.MAX_TOTAL_PIXELS || metadata > ImagePreflight.MAX_TOTAL_METADATA) {
                    throw new AutomationException(AutomationException.Category.RESOURCE_LIMIT,
                            "Images exceed the aggregate decoded pixel or metadata limit");
                }
            }
        }
    }

    private static AutomationException unsupported(String message) {
        return new AutomationException(AutomationException.Category.UNSUPPORTED, message);
    }

    private static final class PngLimitException extends IOException {
    }

    private static final class BoundedPngOutput extends MemoryCacheImageOutputStream {
        private final int maximum;

        private BoundedPngOutput(OutputStream output, int maximum) {
            super(output);
            this.maximum = maximum;
        }

        @Override
        public void write(int value) throws IOException {
            checkLimit(1);
            super.write(value);
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            checkLimit(length);
            super.write(bytes, offset, length);
        }

        @Override
        public void seek(long position) throws IOException {
            if (position > maximum) throw new PngLimitException();
            super.seek(position);
        }

        private void checkLimit(int length) throws PngLimitException {
            if (length > maximum - streamPos) throw new PngLimitException();
        }
    }
}
