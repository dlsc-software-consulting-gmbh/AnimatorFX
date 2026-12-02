package com.dlsc.animatorfx.automation;

import org.junit.jupiter.api.Test;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ImagePreflightTest {
    @Test
    void acceptsSupportedStillImagesWithoutDecodingTheirPixels() throws Exception {
        for (String format : new String[]{"png", "jpeg", "gif", "bmp"}) {
            var size = ImagePreflight.check(still(format));
            assertEquals(2, size.width());
            assertEquals(3, size.height());
        }
    }

    @Test
    void rejectsHugeDeclaredDimensionsBeforePixelAllocation() throws Exception {
        AutomationException error = assertThrows(AutomationException.class,
                () -> ImagePreflight.check(pngHeader(100000, 100000)));
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, error.category());
    }

    @Test
    void checksTheGifLogicalCanvasRatherThanOnlyTheFirstFrameRectangle() throws Exception {
        byte[] gif = still("gif");
        ByteBuffer.wrap(gif).order(ByteOrder.LITTLE_ENDIAN).putShort(6, (short) 65535).putShort(8, (short) 65535);
        AutomationException error = assertThrows(AutomationException.class, () -> ImagePreflight.check(gif));
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, error.category());
        ByteBuffer.wrap(gif).order(ByteOrder.LITTLE_ENDIAN).putShort(6, (short) 4).putShort(8, (short) 4);
        assertEquals(new ImagePreflight.Size(4, 4), ImagePreflight.check(gif));
    }

    @Test
    void rejectsAnimatedGifAndApngRatherThanRenderingAnUncontrolledFrame() throws Exception {
        var writer = ImageIO.getImageWritersByFormatName("gif").next();
        var bytes = new ByteArrayOutputStream();
        try (var output = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(output);
            writer.prepareWriteSequence(null);
            var image = new IIOImage(new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB), null, null);
            writer.writeToSequence(image, null);
            writer.writeToSequence(image, null);
            writer.endWriteSequence();
        } finally {
            writer.dispose();
        }
        AutomationException gif = assertThrows(AutomationException.class, () -> ImagePreflight.check(bytes.toByteArray()));
        assertEquals(AutomationException.Category.UNSUPPORTED, gif.category());
        byte[] apng = withChunk(still("png"), "acTL", ByteBuffer.allocate(8).putInt(2).putInt(0).array());
        AutomationException png = assertThrows(AutomationException.class, () -> ImagePreflight.check(apng));
        assertEquals(AutomationException.Category.UNSUPPORTED, png.category());
    }

    @Test
    void boundsCompressedPngMetadataAndRejectsUnreadableHeaders() throws Exception {
        byte[] png = pngWithCompressedMetadata(1024 * 1024 + 1);
        AutomationException limit = assertThrows(AutomationException.class, () -> ImagePreflight.check(png));
        assertEquals(AutomationException.Category.RESOURCE_LIMIT, limit.category());
        AutomationException invalid = assertThrows(AutomationException.class, () -> ImagePreflight.check(new byte[]{1, 2, 3}));
        assertEquals(AutomationException.Category.UNSUPPORTED, invalid.category());
    }

    static byte[] pngWithCompressedMetadata(int expandedBytes) throws Exception {
        var metadata = new ByteArrayOutputStream();
        metadata.write("Comment".getBytes(StandardCharsets.US_ASCII));
        metadata.write(0);
        metadata.write(0);
        byte[] block = new byte[4096];
        Arrays.fill(block, (byte) 'x');
        try (var deflater = new DeflaterOutputStream(metadata)) {
            for (int remaining = expandedBytes; remaining > 0; remaining -= block.length) {
                deflater.write(block, 0, Math.min(remaining, block.length));
            }
        }
        return withChunk(still("png"), "zTXt", metadata.toByteArray());
    }

    static byte[] pngHeader(int width, int height) throws Exception {
        byte[] png = still("png");
        ByteBuffer.wrap(png).putInt(16, width).putInt(20, height);
        var crc = new CRC32();
        crc.update(png, 12, 17);
        ByteBuffer.wrap(png).putInt(29, (int) crc.getValue());
        return png;
    }

    private static byte[] still(String format) throws Exception {
        var bytes = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB), format, bytes));
        return bytes.toByteArray();
    }

    private static byte[] withChunk(byte[] png, String type, byte[] data) throws Exception {
        byte[] chunkType = type.getBytes(StandardCharsets.US_ASCII);
        var crc = new CRC32();
        crc.update(chunkType);
        crc.update(data);
        var bytes = new ByteArrayOutputStream();
        bytes.write(png, 0, 33);
        bytes.write(ByteBuffer.allocate(4).putInt(data.length).array());
        bytes.write(chunkType);
        bytes.write(data);
        bytes.write(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
        bytes.write(png, 33, png.length - 33);
        return bytes.toByteArray();
    }
}
