package com.dlsc.animatorfx.importer;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.scene.text.Text;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Imports a bounded, declarative subset of FXML as slots without using {@code FXMLLoader}.
 * Only the explicitly supported JavaFX nodes and scalar properties are constructed. Controllers,
 * scripts, includes, bindings, resources, stylesheets and arbitrary classes are rejected.
 */
public final class SafeFxmlImporter {
    private static final int MAX_BYTES = 1024 * 1024;
    private static final int MAX_ELEMENTS = 2048;
    private static final int MAX_DEPTH = 64;
    private static final int MAX_ATTRIBUTES = 32;
    private static final int MAX_TEXT = 4096;
    private static final double MAX_DIMENSION = 4096;
    private static final Set<String> TYPES = Set.of(
            "javafx.scene.Group", "javafx.scene.layout.Pane", "javafx.scene.layout.HBox",
            "javafx.scene.layout.VBox", "javafx.scene.layout.StackPane", "javafx.scene.control.Label",
            "javafx.scene.control.Button", "javafx.scene.shape.Rectangle", "javafx.scene.shape.Circle",
            "javafx.scene.shape.Ellipse", "javafx.scene.shape.Line", "javafx.scene.text.Text");
    private static final Set<String> PACKAGES = Set.of("javafx.scene.*", "javafx.scene.layout.*",
            "javafx.scene.control.*", "javafx.scene.shape.*", "javafx.scene.text.*");

    private SafeFxmlImporter() {
    }

    /**
     * Reads at most 1 MiB, 2,048 elements and 64 levels. Layout bounds are limited to 4,096 pixels.
     * Preview snapshots are deliberately omitted. The caller owns the input stream.
     *
     * @throws IOException if the XML uses unsupported syntax or exceeds a bound
     * @throws IllegalStateException if not called on the JavaFX application thread
     */
    public static FxmlImporter.Result read(InputStream input, String name) throws IOException {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("FXML must be imported on the JavaFX application thread");
        }
        Objects.requireNonNull(input, "input");
        if (name == null || name.isBlank() || name.length() > 256) {
            throw new IOException("Confined FXML requires a non-blank name of at most 256 characters");
        }
        XMLStreamReader xml = null;
        try {
            xml = factory().createXMLStreamReader(new BoundedInput(input));
            var stack = new ArrayDeque<Element>();
            Map<String, Object> namespace = new HashMap<>();
            Node root = null;
            int elements = 0;
            while (xml.hasNext()) {
                int event = xml.next();
                switch (event) {
                    case XMLStreamConstants.DTD, XMLStreamConstants.ENTITY_REFERENCE ->
                            throw new IOException("DTD and entity declarations are not supported");
                    case XMLStreamConstants.PROCESSING_INSTRUCTION -> {
                        String imported = xml.getPIData().trim();
                        if (!"import".equals(xml.getPITarget())
                                || !(TYPES.contains(imported) || PACKAGES.contains(imported))) {
                            throw new IOException("Only allowlisted JavaFX imports are supported");
                        }
                    }
                    case XMLStreamConstants.START_ELEMENT -> {
                        if (++elements > MAX_ELEMENTS || stack.size() >= MAX_DEPTH
                                || xml.getAttributeCount() > MAX_ATTRIBUTES || xml.getNamespaceCount() > MAX_ATTRIBUTES) {
                            throw new IOException("Confined FXML exceeds an element, depth or attribute limit");
                        }
                        validateNamespaces(xml);
                        Element parent = stack.peek();
                        if ("children".equals(xml.getLocalName())) {
                            if (parent == null || parent.wrapper() || !container(parent.node())
                                    || xml.getAttributeCount() != 0) {
                                throw new IOException("children is supported only as a container's property");
                            }
                            stack.push(new Element(parent.node(), true));
                        } else {
                            Node node = create(xml.getLocalName());
                            attributes(xml, node, namespace);
                            if (parent == null) {
                                if (root != null) throw new IOException("Only one root node is supported");
                                root = node;
                            } else {
                                add(parent.node(), node);
                            }
                            stack.push(new Element(node, false));
                        }
                    }
                    case XMLStreamConstants.END_ELEMENT -> stack.pop();
                    case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA, XMLStreamConstants.SPACE -> {
                        if (!xml.isWhiteSpace()) throw new IOException("Use scalar attributes instead of element text");
                    }
                    default -> {
                    }
                }
            }
            if (root == null) throw new IOException("Confined FXML has no root node");
            return FxmlImporter.fromNodes(root, namespace, name, new Warnings(), true);
        } catch (XMLStreamException | IllegalArgumentException e) {
            throw new IOException("Invalid or unsupported confined FXML", e);
        } finally {
            if (xml != null) {
                try {
                    xml.close();
                } catch (XMLStreamException ignored) {
                }
            }
        }
    }

    private static XMLInputFactory factory() throws IOException {
        XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
        try {
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
            factory.setProperty(XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, false);
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setProperty("jdk.xml.maxElementDepth", MAX_DEPTH);
            factory.setProperty("jdk.xml.elementAttributeLimit", MAX_ATTRIBUTES);
            factory.setProperty("jdk.xml.maxXMLNameLimit", 256);
            factory.setXMLResolver((publicId, systemId, base, namespace) -> {
                throw new XMLStreamException("External resources are not supported");
            });
        } catch (IllegalArgumentException e) {
            throw new IOException("The XML parser cannot enforce confined FXML limits", e);
        }
        return factory;
    }

    private static boolean fxNamespace(String namespace) {
        return "http://javafx.com/fxml/1".equals(namespace) || "http://javafx.com/fxml".equals(namespace);
    }

    private static boolean nodeNamespace(String namespace) {
        return namespace == null || namespace.isEmpty()
                || namespace.length() <= 128 && namespace.matches("http://javafx.com/javafx(/[0-9.]+)?");
    }

    private static void validateNamespaces(XMLStreamReader xml) throws IOException {
        if (!nodeNamespace(xml.getNamespaceURI())) throw new IOException("Unsupported node namespace");
        for (int i = 0; i < xml.getNamespaceCount(); i++) {
            String uri = Objects.requireNonNullElse(xml.getNamespaceURI(i), "");
            if (uri.length() > 128 || !(nodeNamespace(uri) || fxNamespace(uri))) {
                throw new IOException("Unsupported namespace declaration");
            }
        }
    }

    private static Node create(String name) throws IOException {
        String simple = name.substring(name.lastIndexOf('.') + 1);
        if (name.contains(".") && !TYPES.contains(name)) throw new IOException("Unsupported node class");
        return switch (simple) {
            case "Group" -> new Group();
            case "Pane" -> new Pane();
            case "VBox" -> new VBox();
            case "HBox" -> new HBox();
            case "StackPane" -> new StackPane();
            case "Label" -> new Label();
            case "Button" -> new Button();
            case "Rectangle" -> new Rectangle();
            case "Circle" -> new Circle();
            case "Ellipse" -> new Ellipse();
            case "Line" -> new Line();
            case "Text" -> new Text();
            default -> throw new IOException("Unsupported node class");
        };
    }

    private static boolean container(Node node) {
        return node instanceof Group || node instanceof Pane;
    }

    private static void add(Node parent, Node child) throws IOException {
        if (parent instanceof Group group) group.getChildren().add(child);
        else if (parent instanceof Pane pane) pane.getChildren().add(child);
        else throw new IOException("Only supported containers may have children");
    }

    private static void attributes(XMLStreamReader xml, Node node, Map<String, Object> namespace) throws IOException {
        for (int i = 0; i < xml.getAttributeCount(); i++) {
            String name = xml.getAttributeLocalName(i);
            String value = xml.getAttributeValue(i);
            if (value.length() > MAX_TEXT || value.startsWith("@") || value.startsWith("$")
                    || value.startsWith("%") || value.contains("${")) {
                throw new IOException("Oversized text, bindings and resource references are not supported");
            }
            String uri = xml.getAttributeNamespace(i);
            if (fxNamespace(uri) && "id".equals(name)) {
                if (value.length() > 128 || !FxmlImporter.isIdentifier(value)
                        || namespace.putIfAbsent(value, node) != null) {
                    throw new IOException("fx:id must be a unique identifier of at most 128 characters");
                }
            } else if (uri != null && !uri.isEmpty()) {
                throw new IOException("Unsupported namespaced attribute");
            } else {
                scalar(node, name, value);
            }
        }
    }

    private static void scalar(Node node, String name, String value) throws IOException {
        switch (name) {
            case "layoutX" -> node.setLayoutX(number(value, -MAX_DIMENSION, MAX_DIMENSION));
            case "layoutY" -> node.setLayoutY(number(value, -MAX_DIMENSION, MAX_DIMENSION));
            case "translateX" -> node.setTranslateX(number(value, -MAX_DIMENSION, MAX_DIMENSION));
            case "translateY" -> node.setTranslateY(number(value, -MAX_DIMENSION, MAX_DIMENSION));
            case "rotate" -> node.setRotate(number(value, -360000, 360000));
            case "scaleX" -> node.setScaleX(number(value, -64, 64));
            case "scaleY" -> node.setScaleY(number(value, -64, 64));
            case "opacity" -> node.setOpacity(number(value, 0, 1));
            case "visible" -> node.setVisible(bool(value));
            case "managed" -> node.setManaged(bool(value));
            default -> {
                if (node instanceof Region region && region(region, name, value)) return;
                if (node instanceof VBox box && "spacing".equals(name)) box.setSpacing(number(value, 0, MAX_DIMENSION));
                else if (node instanceof HBox box && "spacing".equals(name)) box.setSpacing(number(value, 0, MAX_DIMENSION));
                else if ("alignment".equals(name) && node instanceof VBox box) box.setAlignment(Pos.valueOf(value));
                else if ("alignment".equals(name) && node instanceof HBox box) box.setAlignment(Pos.valueOf(value));
                else if ("alignment".equals(name) && node instanceof StackPane pane) pane.setAlignment(Pos.valueOf(value));
                else if (node instanceof Labeled labeled && "text".equals(name)) labeled.setText(value);
                else if (node instanceof Text text && "text".equals(name)) text.setText(value);
                else if (node instanceof Shape shape && "fill".equals(name)) shape.setFill(color(value));
                else if (node instanceof Shape shape && "stroke".equals(name)) shape.setStroke(color(value));
                else if (node instanceof Shape shape && "strokeWidth".equals(name)) shape.setStrokeWidth(number(value, 0, 64));
                else if (!geometry(node, name, value)) throw new IOException("Unsupported scalar property: " + name);
            }
        }
    }

    private static boolean region(Region region, String name, String value) throws IOException {
        switch (name) {
            case "prefWidth" -> region.setPrefWidth(number(value, 0, MAX_DIMENSION));
            case "prefHeight" -> region.setPrefHeight(number(value, 0, MAX_DIMENSION));
            case "minWidth" -> region.setMinWidth(number(value, 0, MAX_DIMENSION));
            case "minHeight" -> region.setMinHeight(number(value, 0, MAX_DIMENSION));
            case "maxWidth" -> region.setMaxWidth(number(value, 0, MAX_DIMENSION));
            case "maxHeight" -> region.setMaxHeight(number(value, 0, MAX_DIMENSION));
            default -> {
                return false;
            }
        }
        return true;
    }

    private static boolean geometry(Node node, String name, String value) throws IOException {
        if (node instanceof Rectangle rectangle) {
            switch (name) {
                case "x" -> rectangle.setX(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                case "y" -> rectangle.setY(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                case "width" -> rectangle.setWidth(number(value, 0, MAX_DIMENSION));
                case "height" -> rectangle.setHeight(number(value, 0, MAX_DIMENSION));
                case "arcWidth" -> rectangle.setArcWidth(number(value, 0, MAX_DIMENSION));
                case "arcHeight" -> rectangle.setArcHeight(number(value, 0, MAX_DIMENSION));
                default -> {
                    return false;
                }
            }
        } else if (node instanceof Circle circle) {
            switch (name) {
                case "centerX" -> circle.setCenterX(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                case "centerY" -> circle.setCenterY(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                case "radius" -> circle.setRadius(number(value, 0, MAX_DIMENSION / 2));
                default -> {
                    return false;
                }
            }
        } else if (node instanceof Ellipse ellipse) {
            switch (name) {
                case "centerX" -> ellipse.setCenterX(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                case "centerY" -> ellipse.setCenterY(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                case "radiusX" -> ellipse.setRadiusX(number(value, 0, MAX_DIMENSION / 2));
                case "radiusY" -> ellipse.setRadiusY(number(value, 0, MAX_DIMENSION / 2));
                default -> {
                    return false;
                }
            }
        } else if (node instanceof Line line) {
            switch (name) {
                case "startX" -> line.setStartX(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                case "startY" -> line.setStartY(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                case "endX" -> line.setEndX(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                case "endY" -> line.setEndY(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                default -> {
                    return false;
                }
            }
        } else if (node instanceof Text text) {
            switch (name) {
                case "x" -> text.setX(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                case "y" -> text.setY(number(value, -MAX_DIMENSION, MAX_DIMENSION));
                case "wrappingWidth" -> text.setWrappingWidth(number(value, 0, MAX_DIMENSION));
                default -> {
                    return false;
                }
            }
        } else {
            return false;
        }
        return true;
    }

    private static Color color(String value) {
        return "null".equals(value) ? null : Color.web(value);
    }

    private static double number(String value, double min, double max) throws IOException {
        double parsed = Double.parseDouble(value);
        if (!Double.isFinite(parsed) || parsed < min || parsed > max) {
            throw new IOException("Numeric property exceeds the confined FXML range");
        }
        return parsed;
    }

    private static boolean bool(String value) throws IOException {
        if ("true".equals(value)) return true;
        if ("false".equals(value)) return false;
        throw new IOException("Boolean properties must be true or false");
    }

    private record Element(Node node, boolean wrapper) {
    }

    private static final class BoundedInput extends FilterInputStream {
        private int consumed;

        BoundedInput(InputStream input) {
            super(input);
        }

        @Override
        public int read() throws IOException {
            int value = in.read();
            if (value >= 0) account(1);
            return value;
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException {
            int read = in.read(bytes, offset, Math.min(length, MAX_BYTES - consumed + 1));
            if (read > 0) account(read);
            return read;
        }

        @Override
        public long skip(long count) throws IOException {
            long skipped = in.skip(Math.min(count, MAX_BYTES - consumed + 1));
            account((int) skipped);
            return skipped;
        }

        private void account(int count) throws IOException {
            consumed += count;
            if (consumed > MAX_BYTES) throw new IOException("Confined FXML exceeds the 1 MiB input limit");
        }

        @Override
        public boolean markSupported() {
            return false;
        }

        @Override
        public void reset() throws IOException {
            throw new IOException("Mark/reset is not supported");
        }
    }
}
