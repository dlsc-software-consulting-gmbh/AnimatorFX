package com.dlsc.animatorfx.automation.cli;

import com.dlsc.animatorfx.automation.AutomationException;
import com.dlsc.animatorfx.automation.DocumentEdits;
import com.dlsc.animatorfx.automation.DocumentSnapshot;
import com.dlsc.animatorfx.automation.FrameRenderer;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.Vec2;
import com.dlsc.animatorfx.model.io.AnimationFile;
import com.dlsc.animatorfx.model.io.AnimationFormatException;
import com.dlsc.animatorfx.model.io.AnimationIO;
import com.dlsc.animatorfx.model.io.AnimationJson;
import com.dlsc.animatorfx.model.io.Json;
import com.dlsc.animatorfx.model.io.JsonWriter;

import java.io.IOException;
import java.io.PrintStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Command-line front end; does not initialize JavaFX for file operations. */
public final class AnimatorCli {
    private static final int MAX_OPERATION_FILE_BYTES = 1024 * 1024;

    private AnimatorCli() {
    }

    public static int run(String[] args, PrintStream out, PrintStream err) {
        try {
            if (args.length < 2) {
                throw new Arguments("Expected a command and file");
            }
            String command = args[0];
            if (!Set.of("inspect", "validate", "edit", "render", "create").contains(command)) {
                throw new Arguments("Unknown command: " + command);
            }
            boolean document = false;
            boolean yes = false;
            Path operations = null;
            Path output = null;
            Double time = null;
            Integer maxSize = null;
            for (int i = 2; i < args.length; i++) {
                switch (args[i]) {
                    case "--document" -> {
                        if (!command.equals("inspect") || document) throw new Arguments("Unexpected --document");
                        document = true;
                    }
                    case "--yes" -> {
                        if (!command.equals("edit") || yes) throw new Arguments("Unexpected --yes");
                        yes = true;
                    }
                    case "--operations" -> {
                        if (!command.equals("edit") || operations != null || ++i >= args.length) {
                            throw new Arguments("Expected one --operations file");
                        }
                        operations = Path.of(args[i]);
                    }
                    case "--output" -> {
                        if (!command.equals("render") || output != null || ++i >= args.length) {
                            throw new Arguments("Expected one --output file");
                        }
                        output = Path.of(args[i]);
                    }
                    case "--time" -> {
                        if (!command.equals("render") || time != null || ++i >= args.length) {
                            throw new Arguments("Expected one --time value");
                        }
                        try {
                            time = Double.parseDouble(args[i]);
                        } catch (NumberFormatException e) {
                            throw new Arguments("Invalid --time value");
                        }
                    }
                    case "--max-size" -> {
                        if (!command.equals("render") || maxSize != null || ++i >= args.length) {
                            throw new Arguments("Expected one --max-size value");
                        }
                        try {
                            maxSize = Integer.parseInt(args[i]);
                        } catch (NumberFormatException e) {
                            throw new Arguments("Invalid --max-size value");
                        }
                    }
                    default -> throw new Arguments("Unexpected argument: " + args[i]);
                }
            }
            if (command.equals("edit") && operations == null) throw new Arguments("edit requires --operations");
            if (command.equals("render") && (output == null || time == null)) {
                throw new Arguments("render requires --time and --output");
            }
            if (command.equals("create")) {
                if (args.length != 2) throw new Arguments("create accepts only an output .afx file");
                Path target = Path.of(args[1]);
                create(target);
                out.println(JsonWriter.write(Map.of("created", target.toString())));
                return 0;
            }
            DocumentSnapshot snapshot = DocumentSnapshot.read(Path.of(args[1]));
            Object result;
            switch (command) {
                case "inspect" -> result = document
                        ? AnimationJson.toJson(snapshot.file().animation()) : summary(snapshot);
                case "validate" -> result = Map.of("valid", true, "revision", snapshot.revision());
                case "render" -> {
                    byte[] png = FrameRenderer.render(snapshot.file(), time, maxSize == null ? 512 : maxSize);
                    writeNew(output, png);
                    result = Map.of("output", output.toString(), "time", time, "revision", snapshot.revision());
                }
                case "edit" -> {
                    DocumentEdits.Result candidate = DocumentEdits.apply(snapshot, operations(operations));
                    if (yes) {
                        err.println(DocumentEdits.REWRITE_WARNING);
                        DocumentEdits.save(candidate);
                    }
                    result = Map.of("written", yes, "revision", snapshot.revision(), "changes", candidate.changes());
                }
                default -> throw new AssertionError(command);
            }
            out.println(JsonWriter.write(result));
            return 0;
        } catch (Arguments | InvalidPathException e) {
            diagnostic(err, "ARGUMENTS", e.getMessage(), null);
            return 2;
        } catch (AutomationException e) {
            diagnostic(err, e.category().name(), e.getMessage(), e.path());
            return switch (e.category()) {
                case INVALID_INPUT, INVALID_DOCUMENT -> 3;
                case UNSUPPORTED -> 4;
                case CONFLICT -> 5;
                case PERMISSION_DENIED, APPROVAL_DENIED, RESOURCE_LIMIT, IO -> 6;
            };
        } catch (AnimationFormatException e) {
            diagnostic(err, "INVALID_INPUT", e.getMessage(), e.jsonPath());
            return 3;
        } catch (IOException e) {
            diagnostic(err, "IO", e.getMessage(), null);
            return 6;
        }
    }

    private static void writeNew(Path output, byte[] bytes) throws IOException {
        OutputStream stream = Files.newOutputStream(output, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        try (stream) {
            stream.write(bytes);
        } catch (IOException e) {
            try {
                Files.deleteIfExists(output);
            } catch (IOException suppressed) {
                e.addSuppressed(suppressed);
            }
            throw e;
        }
    }

    private static void create(Path output) throws IOException, Arguments {
        Path fileName = output.getFileName();
        String file = fileName == null ? "" : fileName.toString();
        if (!file.toLowerCase(Locale.ROOT).endsWith(".afx") || file.length() == 4) {
            throw new Arguments("create requires an output .afx file with a name");
        }
        String name = file.substring(0, file.length() - 4);
        OutputStream stream = Files.newOutputStream(output, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        try (stream) {
            AnimationIO.write(new AnimationFile(Animation.create(name, 800, 600, 3), Map.of()), stream);
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(output);
            } catch (IOException suppressed) {
                e.addSuppressed(suppressed);
            }
            throw e;
        }
    }

    private static Map<String, Object> summary(DocumentSnapshot snapshot) {
        Animation a = snapshot.file().animation();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("revision", snapshot.revision());
        summary.put("name", a.name());
        summary.put("formatVersion", a.formatVersion());
        summary.put("width", a.width());
        summary.put("height", a.height());
        summary.put("duration", a.duration());
        summary.put("frameRate", a.frameRate());
        summary.put("layerCount", Layers.flatten(a).size());
        summary.put("assetCount", a.assets().size());
        return summary;
    }

    private static List<DocumentEdits.Edit> operations(Path path) throws IOException, AutomationException {
        byte[] source;
        try (var input = Files.newInputStream(path)) {
            source = input.readNBytes(MAX_OPERATION_FILE_BYTES + 1);
        }
        if (source.length > MAX_OPERATION_FILE_BYTES) {
            throw new AutomationException(AutomationException.Category.RESOURCE_LIMIT,
                    "Operations file exceeds " + MAX_OPERATION_FILE_BYTES + " bytes");
        }
        Object parsed = Json.parse(new String(source, StandardCharsets.UTF_8));
        if (!(parsed instanceof List<?> list)) throw invalid("Operations must be an array");
        List<DocumentEdits.Edit> edits = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> map)) throw invalid("An operation must be an object");
            String kind = string(map, "kind");
            String id = string(map, "id");
            switch (kind) {
                case "renameLayer" -> {
                    fields(map, Set.of("kind", "id", "name"));
                    edits.add(new DocumentEdits.RenameLayer(id, string(map, "name")));
                }
                case "setValue" -> {
                    fields(map, Set.of("kind", "id", "property", "time", "value", "autoKey"));
                    Object rawTime = map.get("time");
                    Object rawKey = map.get("autoKey");
                    if (!(rawTime instanceof Number time) || !(rawKey instanceof Boolean autoKey)) {
                        throw invalid("setValue requires a numeric time and boolean autoKey");
                    }
                    Object value = map.get("value");
                    if (value instanceof List<?> v && v.size() == 2
                            && v.get(0) instanceof Number x && v.get(1) instanceof Number y) {
                        value = new Vec2(x.doubleValue(), y.doubleValue());
                    }
                    edits.add(new DocumentEdits.SetValue(id, string(map, "property"), time.doubleValue(), value, autoKey));
                }
                default -> throw new AutomationException(AutomationException.Category.UNSUPPORTED,
                        "Unknown operation: " + kind);
            }
        }
        return edits;
    }

    private static void fields(Map<?, ?> map, Set<String> allowed) throws AutomationException {
        if (!allowed.containsAll(map.keySet())) throw invalid("Unexpected operation member");
    }

    private static String string(Map<?, ?> map, String key) throws AutomationException {
        if (map.get(key) instanceof String value) return value;
        throw invalid("Expected string member: " + key);
    }

    private static AutomationException invalid(String message) {
        return new AutomationException(AutomationException.Category.INVALID_INPUT, message);
    }

    private static void diagnostic(PrintStream err, String category, String message, String path) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("error", category);
        result.put("message", message == null ? "" : message);
        if (path != null) result.put("path", path);
        err.println(JsonWriter.write(result));
    }

    private static final class Arguments extends Exception {
        private Arguments(String message) {
            super(message);
        }
    }
}
