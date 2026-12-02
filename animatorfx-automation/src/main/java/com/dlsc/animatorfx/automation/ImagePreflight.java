package com.dlsc.animatorfx.automation;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.zip.InflaterInputStream;

/** Header-only bounds checked before passing an image to a pixel decoder. */
public final class ImagePreflight {
    public static final long MAX_TOTAL_PIXELS = 16L * 1024 * 1024;
    public static final long MAX_TOTAL_METADATA = 4L * 1024 * 1024;
    private static final int MAX_DIMENSION = 8192;
    private static final int MAX_BYTES = 32 * 1024 * 1024;
    private static final int MAX_METADATA = 1024 * 1024;
    private static final Set<String> FORMATS = Set.of("png", "jpeg", "gif", "bmp");

    public record Size(int width, int height, long metadataBytes) {
        public Size(int width, int height) {
            this(width, height, 0);
        }

        public long pixels() {
            return (long) width * height;
        }
    }

    private ImagePreflight() {
    }

    /**
     * Accepts bounded static PNG, JPEG, GIF and BMP headers, without allocating decoded pixels.
     * Animated images are unsupported because their internal clock is not the document clock.
     */
    public static Size check(byte[] bytes) throws AutomationException {
        if (bytes == null || bytes.length == 0) throw unsupported("Image asset is empty or missing");
        if (bytes.length > MAX_BYTES) throw limit("Image asset exceeds 32 MiB");
        ImageReader reader = null;
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw unsupported("Image header cannot be decoded");
            reader = readers.next();
            String format = reader.getFormatName().toLowerCase(Locale.ROOT);
            if (!FORMATS.contains(format)) throw unsupported("Image format is not supported for bounded rendering");
            if ("gif".equals(format)) return checkGif(bytes);
            reader.setInput(input, true, true);
            int width = reader.getWidth(0);
            int height = reader.getHeight(0);
            var size = size(width, height);
            long metadata = "png".equals(format) ? checkPng(bytes) : 0;
            try {
                reader.getWidth(1);
                throw unsupported("Animated or multi-image assets are unsupported");
            } catch (IndexOutOfBoundsException singleImage) {
                return new Size(size.width(), size.height(), metadata);
            }
        } catch (IOException | RuntimeException e) {
            throw new AutomationException(AutomationException.Category.UNSUPPORTED, "Image header cannot be decoded", null, e);
        } finally {
            if (reader != null) reader.dispose();
        }
    }

    private static Size size(int width, int height) throws AutomationException {
        var size = new Size(width, height);
        if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION
                || size.pixels() > MAX_TOTAL_PIXELS) {
            throw limit("Decoded image exceeds dimension or pixel limits");
        }
        return size;
    }

    private static Size checkGif(byte[] bytes) throws AutomationException {
        if (bytes.length < 13) throw unsupported("Truncated GIF header");
        Size canvas = size(unsignedShort(bytes, 6), unsignedShort(bytes, 8));
        int offset = 13;
        if ((bytes[10] & 0x80) != 0) offset += 3 * (1 << ((bytes[10] & 7) + 1));
        int frames = 0;
        int sections = 0;
        while (offset < bytes.length) {
            if (++sections > 4096) throw limit("GIF has too many sections");
            int kind = bytes[offset++] & 0xff;
            if (kind == 0x3b) {
                if (frames == 1) return canvas;
                throw unsupported("GIF has no image");
            }
            if (kind == 0x21) {
                if (offset >= bytes.length) throw unsupported("Truncated GIF extension");
                offset = gifBlocks(bytes, offset + 1);
            } else if (kind == 0x2c) {
                if (++frames > 1) throw unsupported("Animated GIF assets are unsupported");
                if (offset > bytes.length - 9) throw unsupported("Truncated GIF image descriptor");
                int left = unsignedShort(bytes, offset);
                int top = unsignedShort(bytes, offset + 2);
                int width = unsignedShort(bytes, offset + 4);
                int height = unsignedShort(bytes, offset + 6);
                if (width == 0 || height == 0 || left + width > canvas.width() || top + height > canvas.height()) {
                    throw unsupported("GIF image lies outside its logical canvas");
                }
                int packed = bytes[offset + 8] & 0xff;
                offset += 9;
                if ((packed & 0x80) != 0) offset += 3 * (1 << ((packed & 7) + 1));
                if (offset >= bytes.length || bytes[offset] < 2 || bytes[offset] > 8) {
                    throw unsupported("Invalid GIF LZW code size");
                }
                offset = gifBlocks(bytes, offset + 1);
            } else {
                throw unsupported("Invalid GIF section");
            }
        }
        throw unsupported("GIF has no complete trailer");
    }

    private static int gifBlocks(byte[] bytes, int offset) throws AutomationException {
        int blocks = 0;
        while (offset < bytes.length) {
            if (++blocks > 262144) throw limit("GIF has too many data blocks");
            int length = bytes[offset++] & 0xff;
            if (length == 0) return offset;
            if (length > bytes.length - offset) break;
            offset += length;
        }
        throw unsupported("Truncated GIF data");
    }

    private static int unsignedShort(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) | (bytes[offset + 1] & 0xff) << 8;
    }

    private static long checkPng(byte[] bytes) throws IOException, AutomationException {
        var buffer = ByteBuffer.wrap(bytes);
        int offset = 8;
        int chunks = 0;
        long metadata = 0;
        while (offset <= bytes.length - 12) {
            if (++chunks > 4096) throw limit("PNG has too many chunks");
            int length = buffer.getInt(offset);
            if (length < 0 || length > bytes.length - offset - 12) throw unsupported("Truncated PNG chunk");
            String type = new String(bytes, offset + 4, 4, StandardCharsets.US_ASCII);
            int start = offset + 8;
            int end = start + length;
            if ("acTL".equals(type)) throw unsupported("Animated PNG assets are unsupported");
            if (!Set.of("IHDR", "PLTE", "IDAT", "IEND").contains(type)) {
                metadata += length;
                if (metadata > MAX_METADATA) throw limit("PNG metadata exceeds 1 MiB");
                int compressed = compressedMetadata(bytes, type, start, end);
                if (compressed >= 0) {
                    try (var inflater = new InflaterInputStream(new ByteArrayInputStream(bytes, compressed, end - compressed))) {
                        byte[] block = new byte[4096];
                        int count;
                        while ((count = inflater.read(block)) >= 0) {
                            metadata += count;
                            if (metadata > MAX_METADATA) throw limit("Expanded PNG metadata exceeds 1 MiB");
                        }
                    }
                }
            }
            if ("IEND".equals(type)) return metadata;
            offset = end + 4;
        }
        throw unsupported("PNG has no complete end chunk");
    }

    private static int compressedMetadata(byte[] bytes, String type, int start, int end) throws AutomationException {
        if (!"iCCP".equals(type) && !"zTXt".equals(type) && !"iTXt".equals(type)) return -1;
        int separator = zero(bytes, start, Math.min(end, start + 80));
        if (separator <= start || separator + 1 >= end) throw unsupported("Invalid PNG metadata");
        if (!"iTXt".equals(type)) {
            if (bytes[separator + 1] != 0) throw unsupported("Unsupported PNG metadata compression");
            return separator + 2;
        }
        if (separator + 2 >= end || bytes[separator + 2] != 0
                || bytes[separator + 1] < 0 || bytes[separator + 1] > 1) {
            throw unsupported("Invalid PNG international text compression");
        }
        int language = zero(bytes, separator + 3, end);
        int translated = zero(bytes, language + 1, end);
        return bytes[separator + 1] == 1 ? translated + 1 : -1;
    }

    private static int zero(byte[] bytes, int start, int end) throws AutomationException {
        for (int i = start; i < end; i++) if (bytes[i] == 0) return i;
        throw unsupported("Invalid PNG metadata separator");
    }

    private static AutomationException unsupported(String message) {
        return new AutomationException(AutomationException.Category.UNSUPPORTED, message);
    }

    private static AutomationException limit(String message) {
        return new AutomationException(AutomationException.Category.RESOURCE_LIMIT, message);
    }
}
