package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.io.AnimationFile;
import com.dlsc.animatorfx.model.io.AnimationFormatException;
import com.dlsc.animatorfx.model.io.AnimationIO;
import com.dlsc.animatorfx.model.Animation;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** A file revision and the document parsed from exactly those bytes. */
public final class DocumentSnapshot {
    public static final int MAX_ASSET_CHUNK_BYTES = 256 * 1024;

    private final Path source;
    private final String revision;
    private final AnimationFile file;
    private final long accountedBytes;

    private DocumentSnapshot(Path source, String revision, AnimationFile file, long accountedBytes) {
        this.source = source;
        this.revision = revision;
        this.file = copy(file);
        this.accountedBytes = accountedBytes;
    }

    public static DocumentSnapshot read(Path path) throws AutomationException {
        Path source;
        try {
            source = path.toRealPath();
        } catch (IOException e) {
            throw new AutomationException(AutomationException.Category.IO, e.getMessage(), null, e);
        }
        try (InputStream input = Files.newInputStream(source)) {
            return readBounded(source, input, BoundedAnimationIO.Limits.DEFAULT);
        } catch (IOException e) {
            throw new AutomationException(AutomationException.Category.IO, e.getMessage(), null, e);
        }
    }

    /** Reads and hashes the same bounded input without reopening its path. */
    public static DocumentSnapshot readBounded(Path source, InputStream input, BoundedAnimationIO.Limits limits)
            throws AutomationException {
        Objects.requireNonNull(source);
        try {
            var content = BoundedAnimationIO.read(input, limits);
            byte[] bytes = content.bytes();
            return new DocumentSnapshot(source, digest(bytes), AnimationIO.read(new ByteArrayInputStream(bytes)),
                    content.accountedBytes());
        } catch (BoundedAnimationIO.LimitExceededException e) {
            throw new AutomationException(AutomationException.Category.RESOURCE_LIMIT, e.getMessage(), null, e);
        } catch (AnimationFormatException e) {
            throw new AutomationException(AutomationException.Category.INVALID_DOCUMENT, e.getMessage(), e.jsonPath(), e);
        } catch (IOException e) {
            throw new AutomationException(AutomationException.Category.IO, e.getMessage(), null, e);
        }
    }

    public Path source() {
        return source;
    }

    public String revision() {
        return revision;
    }

    /** Input or expanded archive bytes charged to this snapshot's resource budget. */
    public long accountedBytes() {
        return accountedBytes;
    }

    /** The immutable native model, without copying potentially large asset byte arrays. */
    public Animation animation() {
        return file.animation();
    }

    /** Asset sizes without exposing or cloning their contents. */
    public Map<String, Long> assetSizes() {
        Map<String, Long> sizes = new LinkedHashMap<>();
        file.assets().forEach((id, bytes) -> sizes.put(id, (long) bytes.length));
        return Map.copyOf(sizes);
    }

    /** Copies only one bounded byte range from an embedded asset. */
    public byte[] assetChunk(String assetId, long offset, int length) throws AutomationException {
        byte[] bytes = file.assets().get(assetId);
        if (bytes == null) throw new AutomationException(AutomationException.Category.INVALID_INPUT, "Unknown asset");
        if (offset < 0 || length < 1 || length > MAX_ASSET_CHUNK_BYTES || offset > bytes.length - (long) length) {
            throw new AutomationException(AutomationException.Category.INVALID_INPUT, "Invalid asset byte range");
        }
        return java.util.Arrays.copyOfRange(bytes, (int) offset, (int) offset + length);
    }

    public AnimationFile file() {
        return copy(file);
    }

    static AnimationFile copy(AnimationFile file) {
        Map<String, byte[]> assets = new LinkedHashMap<>();
        file.assets().forEach((id, bytes) -> assets.put(id, bytes.clone()));
        return new AnimationFile(file.animation(), assets);
    }

    static String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
