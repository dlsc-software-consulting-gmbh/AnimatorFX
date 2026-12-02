package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Asset;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.*;

class AssetMediaTest {

    @Test
    void probesEverySupportedAssetKindAndRejectsMismatchedOrInvalidContent() throws Exception {
        var image = AssetMedia.probe(Asset.Kind.IMAGE, "still.png", stillPng());
        assertEquals("png", image.format());
        assertEquals(2, image.width());
        assertEquals(3, image.height());

        assertEquals("ttf", AssetMedia.probe(Asset.Kind.FONT, "font.ttf", tinyFont()).format());
        assertEquals("wav", AssetMedia.probe(Asset.Kind.AUDIO, "sound.wav", tinyWave()).format());
        assertEquals("mp4", AssetMedia.probe(Asset.Kind.VIDEO, "clip.mp4", tinyMp4()).format());
        assertThrows(AutomationException.class,
                () -> AssetMedia.probe(Asset.Kind.AUDIO, "wrong.wav", new byte[]{1, 2, 3}));
        assertThrows(AutomationException.class,
                () -> AssetMedia.probe(Asset.Kind.IMAGE, "wrong.png", new byte[]{1, 2, 3}));
        assertThrows(AutomationException.class,
                () -> AssetMedia.probe(Asset.Kind.IMAGE, "corrupt.png", corruptPngPixels()));
    }

    @Test
    void rejectsVideoBoxesWithExternalDataReferences() throws Exception {
        byte[] mp4 = tinyMp4WithExternalDataReference();

        AutomationException error = assertThrows(AutomationException.class,
                () -> AssetMedia.probe(Asset.Kind.VIDEO, "clip.mp4", mp4));

        assertEquals(AutomationException.Category.UNSUPPORTED, error.category());
    }

    @Test
    void mp3RequiresCompleteFramesAndBoundedId3() throws Exception {
        int[] headers = {0xfffb9000, 0xfff39000, 0xffff9000, 0xfff59000, 0xfffb9200, 0xffe39000};
        int[] lengths = {417, 261, 312, 522, 418, 522};
        for (int i = 0; i < headers.length; i++) {
            byte[] frame = new byte[lengths[i]];
            ByteBuffer.wrap(frame).putInt(headers[i]);
            assertEquals("mp3", AssetMedia.probe(Asset.Kind.AUDIO, "sound.mp3", frame).format());
            byte[] truncated = java.util.Arrays.copyOf(frame, frame.length - 1);
            assertThrows(AutomationException.class, () -> AssetMedia.probe(Asset.Kind.AUDIO, "sound.mp3", truncated));
        }
        assertThrows(AutomationException.class, () -> AssetMedia.probe(Asset.Kind.AUDIO, "sound.mp3",
                new byte[]{(byte) 0xff, (byte) 0xfb, (byte) 0x90, 0}));
        byte[] badId3 = new byte[]{'I', 'D', '3', 4, 0, 0, 0, 0, 1, 0};
        assertThrows(AutomationException.class, () -> AssetMedia.probe(Asset.Kind.AUDIO, "sound.mp3", badId3));
        byte[] frame = new byte[417];
        ByteBuffer.wrap(frame).putInt(0xfffb9000);
        byte[] tagged = new byte[10 + frame.length * 2];
        System.arraycopy(new byte[]{'I', 'D', '3', 4, 0, 0, 0, 0, 0, 0}, 0, tagged, 0, 10);
        System.arraycopy(frame, 0, tagged, 10, frame.length);
        System.arraycopy(frame, 0, tagged, 10 + frame.length, frame.length);
        assertEquals("mp3", AssetMedia.probe(Asset.Kind.AUDIO, "tagged.mp3", tagged).format());
        byte[] truncatedSecond = java.util.Arrays.copyOf(tagged, tagged.length - 1);
        assertThrows(AutomationException.class, () -> AssetMedia.probe(Asset.Kind.AUDIO, "tagged.mp3", truncatedSecond));
    }

    private static byte[] tinyFont() {
        byte[] bytes = new byte[32];
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN);
        buffer.putInt(0, 0x00010000).putShort(4, (short) 1);
        buffer.position(12);
        buffer.put("head".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        buffer.putInt(20, 0);
        buffer.putInt(24, 28);
        buffer.putInt(28, 4);
        return bytes;
    }

    private static byte[] stillPng() throws Exception {
        var image = new BufferedImage(2, 3, BufferedImage.TYPE_INT_ARGB);
        var output = new ByteArrayOutputStream();
        assertTrue(javax.imageio.ImageIO.write(image, "png", output));
        return output.toByteArray();
    }

    private static byte[] corruptPngPixels() throws Exception {
        byte[] bytes = stillPng();
        int offset = 8;
        while (offset < bytes.length) {
            int length = ByteBuffer.wrap(bytes, offset, 4).getInt();
            int type = offset + 4;
            int data = offset + 8;
            if (bytes[type] == 'I' && bytes[type + 1] == 'D'
                    && bytes[type + 2] == 'A' && bytes[type + 3] == 'T') {
                bytes[data] = 0;
                CRC32 crc = new CRC32();
                crc.update(bytes, type, length + 4);
                ByteBuffer.wrap(bytes, data + length, 4).putInt((int) crc.getValue());
                return bytes;
            }
            offset = data + length + 4;
        }
        throw new AssertionError("PNG has no IDAT chunk");
    }

    private static byte[] tinyWave() {
        ByteBuffer buffer = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put("RIFF".getBytes()).putInt(36).put("WAVEfmt ".getBytes()).putInt(16);
        buffer.putShort((short) 1).putShort((short) 1).putInt(8000).putInt(8000).putShort((short) 1).putShort((short) 8);
        buffer.put("data".getBytes()).putInt(0);
        return buffer.array();
    }

    private static byte[] tinyMp4() {
        byte[] handler = box("hdlr", boxes(new byte[8], "vide".getBytes()));
        return boxes(box("ftyp", new byte[8]), box("moov", box("trak", box("mdia", handler))),
                box("mdat", new byte[0]));
    }

    private static byte[] tinyMp4WithExternalDataReference() {
        byte[] url = box("url ", new byte[]{0, 0, 0, 0});
        byte[] drefPayload = ByteBuffer.allocate(8 + url.length).order(ByteOrder.BIG_ENDIAN)
                .putInt(0).putInt(1).put(url).array();
        byte[] handler = box("hdlr", boxes(new byte[8], "vide".getBytes()));
        return boxes(box("ftyp", new byte[8]),
                box("moov", box("trak", box("mdia", boxes(handler, box("minf", box("dinf", box("dref", drefPayload))))))),
                box("mdat", new byte[0]));
    }

    private static byte[] box(String type, byte[] payload) {
        return ByteBuffer.allocate(8 + payload.length).order(ByteOrder.BIG_ENDIAN)
                .putInt(8 + payload.length).put(type.getBytes(java.nio.charset.StandardCharsets.US_ASCII))
                .put(payload).array();
    }

    private static byte[] boxes(byte[]... parts) {
        int length = java.util.Arrays.stream(parts).mapToInt(value -> value.length).sum();
        ByteBuffer buffer = ByteBuffer.allocate(length);
        for (byte[] part : parts) buffer.put(part);
        return buffer.array();
    }
}
