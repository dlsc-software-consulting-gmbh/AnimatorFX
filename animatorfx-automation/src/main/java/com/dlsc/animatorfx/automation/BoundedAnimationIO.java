package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.io.AnimationFormatException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.zip.ZipInputStream;

/** Resource limits applied before a native document is passed to the model reader. */
public final class BoundedAnimationIO {

    public record Limits(int inputBytes, int expandedBytes, int entries, int assetBytes) {
        public static final Limits DEFAULT = new Limits(64 * 1024 * 1024, 128 * 1024 * 1024, 2048, 32 * 1024 * 1024);

        public Limits {
            if (inputBytes < 0 || inputBytes > 64 * 1024 * 1024
                    || expandedBytes < 0 || expandedBytes > 128 * 1024 * 1024
                    || entries < 0 || entries > 2048 || assetBytes < 0 || assetBytes > 32 * 1024 * 1024) {
                throw new IllegalArgumentException("Invalid document limits");
            }
        }
    }

    record Content(byte[] bytes, long accountedBytes) {
    }

    static final class LimitExceededException extends IOException {
        LimitExceededException(String message) {
            super(message);
        }
    }

    static Content read(InputStream input, Limits limits) throws IOException {
        Objects.requireNonNull(input);
        Objects.requireNonNull(limits);
        byte[] bytes = input.readNBytes(limits.inputBytes() + 1);
        if (bytes.length > limits.inputBytes()) throw new LimitExceededException("Input exceeds the configured limit");
        if (bytes.length >= 2 && bytes[0] == 'P' && bytes[1] == 'K') {
            return new Content(bytes, Math.max(bytes.length, checkArchive(bytes, limits)));
        }
        if (bytes.length > limits.expandedBytes()) throw new LimitExceededException("Input exceeds the configured limit");
        return new Content(bytes, bytes.length);
    }

    private static long checkArchive(byte[] bytes, Limits limits) throws IOException {
        int entries = 0;
        long total = 0;
        byte[] buffer = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (++entries > limits.entries()) throw new LimitExceededException("Archive has too many entries");
                long size = 0;
                for (int n; (n = zip.read(buffer)) != -1; ) {
                    size += n;
                    total += n;
                    if (total > limits.expandedBytes()) throw new LimitExceededException("Archive expansion exceeds the configured limit");
                    if (!entry.getName().equals("animation.json") && size > limits.assetBytes()) {
                        throw new LimitExceededException("Archive entry exceeds the configured asset limit");
                    }
                }
            }
        } catch (java.util.zip.ZipException | java.io.EOFException | IllegalArgumentException e) {
            throw new AnimationFormatException("Not a valid .afx archive", "", e);
        }
        return total;
    }

    private BoundedAnimationIO() {
    }
}
