package com.dlsc.animatorfx.importer;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Bounded syntax and expansion checks before the general-purpose interchange importers run. */
public final class InterchangePreflight {
    public static final int MAX_SVG_BYTES = 1024 * 1024;
    public static final int MAX_FXML_BYTES = 1024 * 1024;
    public static final int MAX_LOTTIE_BYTES = 8 * 1024 * 1024;
    private static final int MAX_XML_DEPTH = 64;
    private static final int MAX_XML_NODES = 2048;
    private static final int MAX_XML_ATTRIBUTES = 32;
    private static final int MAX_XML_SCALAR = 4096;
    private static final int MAX_LOTTIE_DEPTH = 256;
    private static final int MAX_LOTTIE_VALUES = 100_000;
    private static final int MAX_LOTTIE_SCALAR = 1024 * 1024;
    private static final long MAX_EXPANDED_LAYERS = 4096;

    private InterchangePreflight() {
    }

    public static void svg(byte[] bytes) throws IOException {
        requireSize(bytes, MAX_SVG_BYTES, "SVG");
        XMLInputFactory factory = XMLInputFactory.newFactory();
        try {
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            factory.setProperty("javax.xml.stream.isSupportingExternalEntities", false);
            factory.setProperty(XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, false);
            factory.setXMLResolver((publicID, systemID, baseURI, namespace) -> {
                throw new XMLStreamException("External XML resources are not allowed");
            });
        } catch (IllegalArgumentException e) {
            throw new IOException("The XML parser cannot enforce confined import settings", e);
        }
        Set<String> ids = new HashSet<>();
        int depth = 0;
        int nodes = 0;
        try (var input = new ByteArrayInputStream(bytes)) {
            var reader = factory.createXMLStreamReader(input);
            long scalarCharacters = 0;
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.DTD || event == XMLStreamConstants.ENTITY_REFERENCE) {
                    throw new IOException("SVG DTDs and entity references are not allowed");
                }
                if (event == XMLStreamConstants.START_ELEMENT) {
                    if (++nodes > MAX_XML_NODES || ++depth > MAX_XML_DEPTH) {
                        throw new IOException("SVG structure exceeds import limits");
                    }
                    if (reader.getAttributeCount() > MAX_XML_ATTRIBUTES
                            || reader.getNamespaceCount() > MAX_XML_ATTRIBUTES) {
                        throw new IOException("SVG element has too many attributes or namespaces");
                    }
                    for (int i = 0; i < reader.getAttributeCount(); i++) {
                        String name = reader.getAttributeLocalName(i);
                        String value = reader.getAttributeValue(i);
                        scalarCharacters += value.length();
                        if (value.length() > MAX_XML_SCALAR || scalarCharacters > MAX_SVG_BYTES) {
                            throw new IOException("SVG attribute content exceeds import limits");
                        }
                        if (name.equals("id")) {
                            if (value.length() > 128 || !ids.add(value)) {
                                throw new IOException("SVG IDs must be unique and at most 128 characters");
                            }
                        }
                        if (name.equals("href") || name.equals("src")) {
                            if (value.startsWith("#")) {
                                if (reader.getLocalName().equals("use") && value.length() > 129) {
                                    throw new IOException("SVG use reference exceeds its limit");
                                }
                            } else if (!value.startsWith("data:image/")) {
                                throw new IOException("External SVG resources are not allowed");
                            }
                        }
                        validateUrls(value);
                    }
                } else if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA) {
                    int length = reader.getTextLength();
                    scalarCharacters += length;
                    if (length > MAX_XML_SCALAR || scalarCharacters > MAX_SVG_BYTES) {
                        throw new IOException("SVG text exceeds import limits");
                    }
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    depth--;
                }
            }
            reader.close();
            if (nodes == 0) throw new IOException("SVG document is empty");
        } catch (XMLStreamException e) {
            throw new IOException("SVG XML is invalid or not confined", e);
        }
        SvgImporter.checkBudget(bytes);
    }

    public static void lottie(byte[] bytes) throws IOException {
        requireSize(bytes, MAX_LOTTIE_BYTES, "Lottie JSON");
        String source;
        try {
            source = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new IOException("Lottie JSON is not valid UTF-8", e);
        }
        JsonParser parser = new JsonParser(source);
        Object value = parser.read();
        if (!(value instanceof Map<?, ?> root)) throw new IOException("Lottie document must be an object");
        Map<String, List<?>> precompositions = new HashMap<>();
        Object assetsValue = root.get("assets");
        if (assetsValue instanceof List<?> assets) {
            for (Object item : assets) {
                if (!(item instanceof Map<?, ?> asset)) continue;
                Object id = asset.get("id");
                Object layers = asset.get("layers");
                if (id instanceof String key && layers instanceof List<?> list) {
                    if (precompositions.putIfAbsent(key, list) != null) {
                        throw new IOException("Lottie precomposition IDs must be unique");
                    }
                }
                Object path = asset.get("p");
                Object directory = asset.get("u");
                if (path instanceof String p && !p.isEmpty() && !p.startsWith("data:")
                        && directory instanceof String u && !u.isEmpty()) {
                    throw new IOException("External Lottie image resources are not allowed");
                }
                if (path instanceof String p && p.startsWith("data:")) {
                    int comma = p.indexOf(',');
                    if (comma < 0 || !p.substring(0, comma).endsWith(";base64")) {
                        throw new IOException("Embedded Lottie image data must use base64");
                    }
                    long expanded = (p.length() - comma - 1L) / 4 * 3;
                    if (p.endsWith("==")) expanded -= 2;
                    else if (p.endsWith("=")) expanded--;
                    if (expanded < 0 || expanded > 32L * 1024 * 1024) {
                        throw new IOException("Embedded Lottie image exceeds 32 MiB");
                    }
                }
            }
        }
        Object layers = root.get("layers");
        if (!(layers instanceof List<?> list)) throw new IOException("Lottie document has no layer list");
        long expanded = expandLayers(list, precompositions, new HashSet<>(), 0);
        if (expanded > MAX_EXPANDED_LAYERS) throw new IOException("Lottie precomposition expansion exceeds 4096 layers");
    }

    private static long expandLayers(List<?> layers, Map<String, List<?>> precompositions, Set<String> visiting,
                                     int depth) throws IOException {
        if (depth > 32) throw new IOException("Lottie precomposition depth exceeds 32 levels");
        long total = 0;
        for (Object value : layers) {
            if (!(value instanceof Map<?, ?> layer)) throw new IOException("Lottie layer must be an object");
            total++;
            Object reference = layer.get("refId");
            if (reference instanceof String id && precompositions.containsKey(id)) {
                if (!visiting.add(id)) throw new IOException("Cyclic Lottie precomposition references");
                total += expandLayers(precompositions.get(id), precompositions, visiting, depth + 1);
                visiting.remove(id);
            }
            if (total > MAX_EXPANDED_LAYERS) throw new IOException("Lottie precomposition expansion exceeds 4096 layers");
        }
        return total;
    }

    private static void validateUrls(String value) throws IOException {
        String lower = value.toLowerCase(java.util.Locale.ROOT);
        int offset = 0;
        while ((offset = lower.indexOf("url(", offset)) >= 0) {
            int end = lower.indexOf(')', offset + 4);
            if (end < 0) throw new IOException("Unterminated SVG URL reference");
            String target = value.substring(offset + 4, end).strip().replace("\"", "").replace("'", "");
            if (!target.startsWith("#")) throw new IOException("External SVG URLs are not allowed");
            offset = end + 1;
        }
    }

    private static void requireSize(byte[] bytes, int limit, String format) throws IOException {
        if (bytes == null || bytes.length == 0 || bytes.length > limit) {
            throw new IOException(format + " input is empty or exceeds " + limit + " bytes");
        }
    }

    private static final class JsonParser {
        private final String source;
        private int offset;
        private int values;
        private long scalarCharacters;

        private JsonParser(String source) {
            this.source = source;
        }

        private Object read() throws IOException {
            Object result = value(0);
            whitespace();
            if (offset != source.length()) throw invalid();
            return result;
        }

        private Object value(int depth) throws IOException {
            whitespace();
            if (depth > MAX_LOTTIE_DEPTH || ++values > MAX_LOTTIE_VALUES) throw invalid();
            if (offset >= source.length()) throw invalid();
            return switch (source.charAt(offset)) {
                case '{' -> object(depth + 1);
                case '[' -> array(depth + 1);
                case '"' -> string();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> number();
            };
        }

        private Map<String, Object> object(int depth) throws IOException {
            offset++;
            whitespace();
            Map<String, Object> result = new LinkedHashMap<>();
            if (take('}')) return result;
            while (true) {
                whitespace();
                if (offset >= source.length() || source.charAt(offset) != '"') throw invalid();
                String key = string();
                whitespace();
                if (!take(':') || result.containsKey(key)) throw invalid();
                result.put(key, value(depth));
                whitespace();
                if (take('}')) return result;
                if (!take(',')) throw invalid();
            }
        }

        private List<Object> array(int depth) throws IOException {
            offset++;
            whitespace();
            List<Object> result = new ArrayList<>();
            if (take(']')) return result;
            while (true) {
                result.add(value(depth));
                whitespace();
                if (take(']')) return result;
                if (!take(',')) throw invalid();
            }
        }

        private String string() throws IOException {
            offset++;
            StringBuilder result = new StringBuilder();
            while (offset < source.length()) {
                char character = source.charAt(offset++);
                if (character == '"') {
                    scalarCharacters += result.length();
                    if (result.length() > MAX_LOTTIE_SCALAR || scalarCharacters > MAX_LOTTIE_BYTES) throw invalid();
                    return result.toString();
                }
                if (character == '\\') {
                    if (offset >= source.length()) throw invalid();
                    char escaped = source.charAt(offset++);
                    switch (escaped) {
                        case '"', '\\', '/' -> result.append(escaped);
                        case 'b' -> result.append('\b');
                        case 'f' -> result.append('\f');
                        case 'n' -> result.append('\n');
                        case 'r' -> result.append('\r');
                        case 't' -> result.append('\t');
                        case 'u' -> {
                            if (offset > source.length() - 4) throw invalid();
                            try {
                                result.append((char) Integer.parseInt(source.substring(offset, offset + 4), 16));
                            } catch (NumberFormatException e) {
                                throw invalid();
                            }
                            offset += 4;
                        }
                        default -> throw invalid();
                    }
                } else {
                    if (character < 0x20) throw invalid();
                    result.append(character);
                }
                if (result.length() > MAX_LOTTIE_SCALAR) throw invalid();
            }
            throw invalid();
        }

        private Object number() throws IOException {
            int start = offset;
            while (offset < source.length() && "-+0123456789.eE".indexOf(source.charAt(offset)) >= 0) offset++;
            if (start == offset || offset - start > 256) throw invalid();
            try {
                double result = Double.parseDouble(source.substring(start, offset));
                if (!Double.isFinite(result)) throw invalid();
                return result;
            } catch (NumberFormatException e) {
                throw invalid();
            }
        }

        private Object literal(String token, Object result) throws IOException {
            if (!source.startsWith(token, offset)) throw invalid();
            offset += token.length();
            return result;
        }

        private boolean take(char expected) {
            if (offset < source.length() && source.charAt(offset) == expected) {
                offset++;
                return true;
            }
            return false;
        }

        private void whitespace() {
            while (offset < source.length() && Character.isWhitespace(source.charAt(offset))) offset++;
        }

        private IOException invalid() {
            return new IOException("Lottie JSON is invalid or exceeds structural limits");
        }
    }
}
