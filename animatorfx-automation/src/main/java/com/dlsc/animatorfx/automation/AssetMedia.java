package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Asset;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/** Bounded, non-fetching media probes used before bytes enter a staged document. */
public final class AssetMedia {
    public static final int MAX_BYTES = 32 * 1024 * 1024;
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif", "bmp");
    private static final Set<String> FONT_EXTENSIONS = Set.of("ttf", "otf", "woff", "woff2");
    private static final Set<String> AUDIO_EXTENSIONS = Set.of("wav", "mp3", "aac", "m4a", "ogg", "flac");
    private static final Set<String> VIDEO_EXTENSIONS = Set.of("mp4", "m4v");

    private AssetMedia() {
    }

    public static Probe probe(Asset.Kind kind, String fileName, byte[] bytes) throws AutomationException {
        if (kind == null || fileName == null || bytes == null || bytes.length == 0) {
            throw unsupported("A nonempty media file and kind are required");
        }
        if (bytes.length > MAX_BYTES) throw limited("Asset exceeds 32 MiB");
        String extension = extension(fileName);
        return switch (kind) {
            case IMAGE -> image(extension, bytes);
            case FONT -> font(extension, bytes);
            case AUDIO -> audio(extension, bytes);
            case VIDEO -> video(extension, bytes);
        };
    }

    private static Probe image(String extension, byte[] bytes) throws AutomationException {
        if (!IMAGE_EXTENSIONS.contains(extension) || !matchesImage(extension, bytes)) {
            throw unsupported("Image extension and content do not match a supported still-image format");
        }
        ImagePreflight.Size size = ImagePreflight.check(bytes);
        decodeImage(bytes);
        return new Probe(extension.equals("jpg") ? "jpeg" : extension, size.width(), size.height());
    }

    private static void decodeImage(byte[] bytes) throws AutomationException {
        ImageReader reader = null;
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw unsupported("Image pixels cannot be decoded");
            reader = readers.next();
            reader.setInput(input, true, true);
            if (reader.read(0) == null) throw unsupported("Image pixels cannot be decoded");
        } catch (IOException | RuntimeException e) {
            throw new AutomationException(AutomationException.Category.UNSUPPORTED,
                    "Image pixels cannot be decoded", null, e);
        } finally {
            if (reader != null) reader.dispose();
        }
    }

    private static Probe font(String extension, byte[] bytes) throws AutomationException {
        if (!FONT_EXTENSIONS.contains(extension)) throw unsupported("Font format is not supported");
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN);
        if (extension.equals("ttf") || extension.equals("otf")) {
            if (bytes.length < 12) throw unsupported("Truncated sfnt font");
            int signature = data.getInt(0);
            if (extension.equals("ttf") && signature != 0x00010000
                    || extension.equals("otf") && signature != tag("OTTO")) {
                throw unsupported("Font extension and sfnt signature do not match");
            }
            int tables = Short.toUnsignedInt(data.getShort(4));
            if (tables < 1 || tables > 256 || 12L + (long) tables * 16 > bytes.length) {
                throw unsupported("Invalid sfnt table directory");
            }
            for (int i = 0; i < tables; i++) {
                int entry = 12 + i * 16;
                long offset = Integer.toUnsignedLong(data.getInt(entry + 8));
                long length = Integer.toUnsignedLong(data.getInt(entry + 12));
                if (offset > bytes.length || length > bytes.length - offset) {
                    throw unsupported("Font table lies outside the granted file");
                }
            }
        } else {
            int minimum = extension.equals("woff2") ? 48 : 44;
            if (bytes.length < minimum || data.getInt(0) != tag(extension.equals("woff") ? "wOFF" : "wOF2")
                    || Integer.toUnsignedLong(data.getInt(8)) != bytes.length) {
                throw unsupported("Invalid WOFF font header");
            }
            int tables = Short.toUnsignedInt(data.getShort(12));
            if (tables < 1 || tables > 256
                    || extension.equals("woff") && 44L + (long) tables * 20 > bytes.length
                    || extension.equals("woff2") && Integer.toUnsignedLong(data.getInt(20)) > bytes.length - 48L) {
                throw unsupported("Invalid WOFF table directory");
            }
            for (int i = 0; extension.equals("woff") && i < tables; i++) {
                int entry = 44 + i * 20;
                long offset = Integer.toUnsignedLong(data.getInt(entry));
                long length = Integer.toUnsignedLong(data.getInt(entry + 4));
                long original = Integer.toUnsignedLong(data.getInt(entry + 8));
                if (offset > bytes.length || length > bytes.length - offset || original > MAX_BYTES) {
                    throw unsupported("WOFF table lies outside the granted file");
                }
            }
        }
        return new Probe(extension, 0, 0);
    }

    private static Probe audio(String extension, byte[] bytes) throws AutomationException {
        if (!AUDIO_EXTENSIONS.contains(extension)) throw unsupported("Audio format is not supported");
        boolean valid = switch (extension) {
            case "wav" -> wave(bytes);
            case "mp3" -> mp3(bytes);
            case "aac" -> adts(bytes);
            case "ogg" -> ogg(bytes);
            case "flac" -> flac(bytes);
            case "m4a" -> mp4(bytes, false);
            default -> false;
        };
        if (!valid) throw unsupported("Audio content is not a bounded supported stream");
        return new Probe(extension, 0, 0);
    }

    private static Probe video(String extension, byte[] bytes) throws AutomationException {
        if (!VIDEO_EXTENSIONS.contains(extension) || !mp4(bytes, true)) {
            throw unsupported("Video content is not a supported self-contained MP4/M4V");
        }
        return new Probe(extension, 0, 0);
    }

    private static boolean matchesImage(String extension, byte[] bytes) {
        return switch (extension) {
            case "png" -> bytes.length >= 8 && bytes[0] == (byte) 0x89 && bytes[1] == 'P'
                    && bytes[2] == 'N' && bytes[3] == 'G' && bytes[4] == 13 && bytes[5] == 10;
            case "jpg", "jpeg" -> bytes.length >= 3 && bytes[0] == (byte) 0xff
                    && bytes[1] == (byte) 0xd8 && bytes[2] == (byte) 0xff;
            case "gif" -> bytes.length >= 6 && (ascii(bytes, 0, "GIF87a") || ascii(bytes, 0, "GIF89a"));
            case "bmp" -> bytes.length >= 14 && ascii(bytes, 0, "BM");
            default -> false;
        };
    }

    private static boolean wave(byte[] bytes) {
        if (bytes.length < 44 || !ascii(bytes, 0, "RIFF") || !ascii(bytes, 8, "WAVE")) return false;
        long end = Integer.toUnsignedLong(leInt(bytes, 4)) + 8;
        if (end > bytes.length || end < 44) return false;
        boolean format = false;
        boolean data = false;
        int offset = 12;
        while (offset <= end - 8) {
            long size = Integer.toUnsignedLong(leInt(bytes, offset + 4));
            long next = offset + 8L + size + (size & 1);
            if (next > end) return false;
            if (ascii(bytes, offset, "fmt ")) {
                if (size < 16) return false;
                int codec = Short.toUnsignedInt(leShort(bytes, offset + 8));
                int channels = Short.toUnsignedInt(leShort(bytes, offset + 10));
                long rate = Integer.toUnsignedLong(leInt(bytes, offset + 12));
                format = codec != 0 && channels > 0 && rate > 0;
            } else if (ascii(bytes, offset, "data")) {
                data = true;
            }
            offset = (int) next;
        }
        return format && data && offset == end;
    }

    private static boolean mp3(byte[] bytes) {
        int offset = 0;
        if (bytes.length >= 3 && ascii(bytes, 0, "ID3")) {
            if (bytes.length < 10 || bytes[3] < 2 || bytes[3] > 4 || bytes[4] == (byte) 0xff) return false;
            int flags = bytes[5] & 0xff;
            if ((flags & (bytes[3] == 2 ? 0x3f : bytes[3] == 3 ? 0x1f : 0x0f)) != 0) return false;
            if ((bytes[6] & 0x80) != 0 || (bytes[7] & 0x80) != 0 || (bytes[8] & 0x80) != 0 || (bytes[9] & 0x80) != 0) return false;
            long length = (bytes[6] & 0x7fL) << 21 | (bytes[7] & 0x7fL) << 14
                    | (bytes[8] & 0x7fL) << 7 | (bytes[9] & 0x7fL);
            long end = 10 + length + (bytes[3] == 4 && (flags & 0x10) != 0 ? 10 : 0);
            if (end > bytes.length) return false;
            offset = (int) end;
        }
        int frames = 0;
        int[][] mpeg1 = {
                {0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448},
                {0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384},
                {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320}
        };
        int[][] mpeg2 = {
                {0, 32, 48, 56, 64, 80, 96, 112, 128, 144, 160, 176, 192, 224, 256},
                {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160}
        };
        while (offset < bytes.length) {
            if (frames > 0 && bytes.length - offset == 128 && ascii(bytes, offset, "TAG")) return true;
            if (bytes.length - offset < 4) return false;
            int header = beInt(bytes, offset);
            int version = (header >>> 19) & 3;
            int layer = (header >>> 17) & 3;
            int bitrate = (header >>> 12) & 15;
            int sample = (header >>> 10) & 3;
            if ((header & 0xffe00000) != 0xffe00000 || version == 1 || layer == 0
                    || bitrate == 0 || bitrate == 15 || sample == 3 || (header & 3) == 2) return false;
            int rate = new int[]{44100, 48000, 32000}[sample] / (version == 3 ? 1 : version == 2 ? 2 : 4);
            int kbps = version == 3 ? mpeg1[3 - layer][bitrate] : mpeg2[layer == 3 ? 0 : 1][bitrate];
            int padding = (header >>> 9) & 1;
            int length = layer == 3 ? (12 * kbps * 1000 / rate + padding) * 4
                    : (layer == 1 && version != 3 ? 72 : 144) * kbps * 1000 / rate + padding;
            if (length < ((header & 0x10000) == 0 ? 6 : 4) || length > bytes.length - offset) return false;
            offset += length;
            frames++;
        }
        return frames > 0;
    }

    private static boolean adts(byte[] bytes) {
        int offset = 0;
        int frames = 0;
        while (offset < bytes.length) {
            if (bytes.length - offset < 7 || (bytes[offset] & 0xff) != 0xff
                    || (bytes[offset + 1] & 0xf6) != 0xf0 || ((bytes[offset + 2] >>> 2) & 15) == 15) return false;
            int length = (bytes[offset + 3] & 3) << 11 | (bytes[offset + 4] & 0xff) << 3
                    | (bytes[offset + 5] & 0xe0) >>> 5;
            int header = (bytes[offset + 1] & 1) == 0 ? 9 : 7;
            if (length < header || length > bytes.length - offset) return false;
            offset += length;
            if (++frames > 1_000_000) return false;
        }
        return frames > 0;
    }

    private static boolean ogg(byte[] bytes) {
        int offset = 0;
        int pages = 0;
        while (offset < bytes.length) {
            if (bytes.length - offset < 27 || !ascii(bytes, offset, "OggS") || bytes[offset + 4] != 0) return false;
            int segments = bytes[offset + 26] & 0xff;
            if (segments > bytes.length - offset - 27) return false;
            int body = 0;
            for (int i = 0; i < segments; i++) body += bytes[offset + 27 + i] & 0xff;
            long next = offset + 27L + segments + body;
            if (next > bytes.length) return false;
            offset = (int) next;
            if (++pages > 100_000) return false;
        }
        return pages > 0 && offset == bytes.length && (bytes[5] & 2) != 0;
    }

    private static boolean flac(byte[] bytes) {
        return bytes.length >= 42 && ascii(bytes, 0, "fLaC") && (bytes[4] & 0x7f) == 0
                && bytes[5] == 0 && bytes[6] == 0 && bytes[7] == 34;
    }

    private static boolean mp4(byte[] bytes, boolean requireVideo) throws AutomationException {
        boolean ftyp = false;
        boolean moov = false;
        boolean mdat = false;
        Set<String> handlers = new java.util.HashSet<>();
        int offset = 0;
        while (offset < bytes.length) {
            Box box = box(bytes, offset, bytes.length);
            switch (box.type()) {
                case "ftyp" -> ftyp = true;
                case "moov" -> {
                    moov = true;
                    walkBoxes(bytes, box.content(), box.end(), handlers, 1);
                }
                case "mdat" -> mdat = true;
            }
            offset = box.end();
        }
        return offset == bytes.length && ftyp && moov && mdat && handlers.contains(requireVideo ? "vide" : "soun");
    }

    private static void walkBoxes(byte[] bytes, int start, int end, Set<String> handlers, int depth)
            throws AutomationException {
        if (depth > 32) throw unsupported("MP4 box nesting exceeds 32 levels");
        int offset = start;
        while (offset < end) {
            Box box = box(bytes, offset, end);
            if (box.type().equals("dref")) {
                if (box.content() > box.end() - 8) throw unsupported("Truncated MP4 data reference table");
                long count = Integer.toUnsignedLong(beInt(bytes, box.content() + 4));
                if (count > 2048) throw limited("MP4 has too many data references");
                int cursor = box.content() + 8;
                for (long i = 0; i < count; i++) {
                    Box entry = box(bytes, cursor, box.end());
                    if (!(entry.type().equals("url ") || entry.type().equals("urn "))
                            || entry.content() > entry.end() - 4 || (bytes[entry.content() + 3] & 1) == 0) {
                        throw unsupported("MP4 data reference points outside the granted asset");
                    }
                    cursor = entry.end();
                }
                if (cursor != box.end()) throw unsupported("Invalid MP4 data reference table");
            } else if (box.type().equals("url ") || box.type().equals("urn ")) {
                throw unsupported("External MP4 references are not allowed");
            } else if (box.type().equals("hdlr")) {
                if (box.content() > box.end() - 12) throw unsupported("Truncated MP4 handler box");
                String handler = new String(bytes, box.content() + 8, 4, StandardCharsets.US_ASCII);
                if (handler.equals("vide") || handler.equals("soun")) handlers.add(handler);
            } else if (isContainer(box.type())) {
                int content = box.content();
                if (box.type().equals("meta")) content += 4;
                if (content > box.end()) throw unsupported("Truncated MP4 container");
                walkBoxes(bytes, content, box.end(), handlers, depth + 1);
            }
            offset = box.end();
        }
    }

    private static boolean isContainer(String type) {
        return Set.of("moov", "trak", "mdia", "minf", "stbl", "edts", "dinf", "mvex", "moof",
                "traf", "mfra", "udta", "meta", "ilst").contains(type);
    }

    private static Box box(byte[] bytes, int offset, int end) throws AutomationException {
        if (offset < 0 || end > bytes.length || offset > end - 8) throw unsupported("Truncated MP4 box");
        long size = Integer.toUnsignedLong(beInt(bytes, offset));
        String type = new String(bytes, offset + 4, 4, StandardCharsets.US_ASCII);
        int header = 8;
        if (size == 1) {
            if (offset > end - 16) throw unsupported("Truncated large MP4 box");
            size = ByteBuffer.wrap(bytes, offset + 8, 8).order(ByteOrder.BIG_ENDIAN).getLong();
            if (size < 0) throw unsupported("Invalid large MP4 box");
            header = 16;
        } else if (size == 0) {
            size = end - offset;
        }
        if (size < header || size > end - (long) offset) throw unsupported("Invalid MP4 box size");
        return new Box(type, offset + header, offset + (int) size);
    }

    private static String extension(String name) throws AutomationException {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) throw unsupported("Asset name needs a supported extension");
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static int tag(String value) {
        return ByteBuffer.wrap(value.getBytes(StandardCharsets.US_ASCII)).getInt();
    }

    private static int beInt(byte[] bytes, int offset) {
        return ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.BIG_ENDIAN).getInt();
    }

    private static int leInt(byte[] bytes, int offset) {
        return ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    private static short leShort(byte[] bytes, int offset) {
        return ByteBuffer.wrap(bytes, offset, 2).order(ByteOrder.LITTLE_ENDIAN).getShort();
    }

    private static boolean ascii(byte[] bytes, int offset, String value) {
        if (offset < 0 || offset > bytes.length - value.length()) return false;
        for (int i = 0; i < value.length(); i++) if (bytes[offset + i] != (byte) value.charAt(i)) return false;
        return true;
    }

    private static AutomationException unsupported(String message) {
        return new AutomationException(AutomationException.Category.UNSUPPORTED, message);
    }

    private static AutomationException limited(String message) {
        return new AutomationException(AutomationException.Category.RESOURCE_LIMIT, message);
    }

    public record Probe(String format, int width, int height) {
    }

    private record Box(String type, int content, int end) {
    }
}
