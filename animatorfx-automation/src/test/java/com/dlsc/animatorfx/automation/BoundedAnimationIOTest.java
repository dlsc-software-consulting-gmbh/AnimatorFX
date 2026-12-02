package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.io.AnimationFile;
import com.dlsc.animatorfx.model.io.AnimationIO;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class BoundedAnimationIOTest {

    @Test
    void preservesAssetsAndRevisionOfOriginalBytes() throws Exception {
        Asset asset = new Asset("image", Asset.Kind.IMAGE, "assets/image.png", "Image");
        Animation animation = Animation.create("test", 100, 100, 2).withAssets(List.of(asset));
        var archive = new ByteArrayOutputStream();
        AnimationIO.write(new AnimationFile(animation, Map.of("image", new byte[]{1, 2, 3})), archive);
        byte[] bytes = archive.toByteArray();
        DocumentSnapshot snapshot = DocumentSnapshot.readBounded(Path.of("test.afx"), new ByteArrayInputStream(bytes),
                new BoundedAnimationIO.Limits(4096, 4096, 10, 4));
        assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)),
                snapshot.revision());
        assertArrayEquals(new byte[]{1, 2, 3}, snapshot.file().assets().get("image"));
        snapshot.file().assets().get("image")[0] = 9;
        assertArrayEquals(new byte[]{1, 2, 3}, snapshot.file().assets().get("image"));
    }

    @Test
    void rejectsInputAndArchiveExpansionLimits() throws Exception {
        byte[] archive = zip(Map.of("animation.json", "{}".getBytes(StandardCharsets.UTF_8),
                "asset", new byte[100]));
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, assertThrows(AutomationException.class,
                () -> read(archive, 10, 1000, 10, 1000)).category());
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, assertThrows(AutomationException.class,
                () -> read(archive, 4096, 50, 10, 1000)).category());
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, assertThrows(AutomationException.class,
                () -> read(archive, 4096, 1000, 1, 1000)).category());
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, assertThrows(AutomationException.class,
                () -> read(archive, 4096, 1000, 10, 50)).category());
    }

    @Test
    void rejectsTruncatedEntryData() throws Exception {
        byte[] archive = zip(Map.of("animation.json", new byte[100]));
        byte[] truncated = Arrays.copyOf(archive, 45);
        AutomationException error = assertThrows(AutomationException.class,
                () -> read(truncated, 4096, 4096, 10, 1000));
        assertEquals(AutomationException.Category.INVALID_DOCUMENT, error.category());
    }

    @Test
    void preservesNativeFormatDiagnostics() {
        byte[] invalid = "{\"formatVersion\":4}".getBytes(StandardCharsets.UTF_8);
        AutomationException error = assertThrows(AutomationException.class,
                () -> read(invalid, 4096, 4096, 10, 1000));
        assertEquals(AutomationException.Category.INVALID_DOCUMENT, error.category());
        assertNotNull(error.path());
    }

    private DocumentSnapshot read(byte[] bytes, int input, int expanded, int entries, int asset)
            throws AutomationException {
        return DocumentSnapshot.readBounded(Path.of("test.afx"), new ByteArrayInputStream(bytes),
                new BoundedAnimationIO.Limits(input, expanded, entries, asset));
    }

    private byte[] zip(Map<String, byte[]> entries) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (var entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
}
