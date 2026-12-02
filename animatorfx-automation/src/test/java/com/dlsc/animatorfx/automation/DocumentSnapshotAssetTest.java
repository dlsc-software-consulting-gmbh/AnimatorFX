package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.io.AnimationFile;
import com.dlsc.animatorfx.model.io.AnimationIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DocumentSnapshotAssetTest {
    @TempDir
    Path directory;

    @Test
    void reportsAssetSizesAndCopiesOnlyRequestedChunk() throws Exception {
        Asset asset = new Asset("image", Asset.Kind.IMAGE, "assets/image.png", "Image");
        Path path = directory.resolve("snapshot.afx");
        AnimationIO.write(new AnimationFile(Animation.create("assets", 100, 100, 2).withAssets(List.of(asset)),
                Map.of("image", new byte[]{0, 1, 2, 3, 4, 5})), path);
        DocumentSnapshot snapshot = DocumentSnapshot.read(path);

        assertEquals(6, snapshot.assetSizes().get("image"));
        byte[] chunk = snapshot.assetChunk("image", 2, 3);
        assertArrayEquals(new byte[]{2, 3, 4}, chunk);
        chunk[0] = 9;
        assertArrayEquals(new byte[]{2, 3, 4}, snapshot.assetChunk("image", 2, 3));
        assertThrows(AutomationException.class, () -> snapshot.assetChunk("image", 7, 0));
        assertThrows(AutomationException.class, () -> snapshot.assetChunk("missing", 0, 1));
    }
}
