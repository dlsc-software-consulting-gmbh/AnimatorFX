package com.dlsc.animatorfx.editor.ui;

import com.dlsc.gemsfx.DialogPane;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.awt.Desktop;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;

/**
 * The dialogs of the application: the file choosers of the platform, and questions and messages
 * that show inside the main window, in its {@link DialogLayer}.
 */
public final class SystemDialogs implements Dialogs {

    private static final FileChooser.ExtensionFilter AFX =
            new FileChooser.ExtensionFilter("AnimatorFX documents (*.afx)", "*.afx");
    private static final String EXTENSION = ".afx";
    private static final String RESOURCES = "/com/dlsc/animatorfx/editor/";
    private static final double QUESTION_WIDTH = 440;
    private static final double LIST_WIDTH = 640;

    private final DialogLayer layer;
    private Path lastDirectory;

    SystemDialogs(DialogLayer layer) {
        this.layer = layer;
    }

    @Override
    public Optional<Path> chooseOpenFile(Window owner) {
        FileChooser chooser = chooser("Open");
        return remember(chooser.showOpenDialog(owner));
    }

    @Override
    public Optional<Path> chooseSaveFile(Window owner, String suggestedName) {
        FileChooser chooser = chooser("Save As");
        chooser.setInitialFileName(suggestedName.endsWith(EXTENSION) ? suggestedName : suggestedName + EXTENSION);
        return remember(chooser.showSaveDialog(owner)).map(SystemDialogs::withExtension);
    }

    /**
     * The file with {@code .afx} added to its name, unless the name ends with it already, in
     * upper or lower case: a name with another dot in it is not a name with an extension.
     */
    static Path withExtension(Path path) {
        String name = path.getFileName().toString();
        return name.toLowerCase(Locale.ROOT).endsWith(EXTENSION) ? path : path.resolveSibling(name + EXTENSION);
    }

    @Override
    public CompletableFuture<AudioPlacement> chooseAudioInsertion(double cursorTime) {
        ButtonType beginning = new ButtonType("Beginning", ButtonData.NO);
        ButtonType cursor = new ButtonType("Current Time Cursor", ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Cancel", ButtonData.CANCEL_CLOSE);
        DialogPane.Dialog<Void> dialog = layer.dialog(DialogPane.Type.CONFIRMATION, "Insert Audio",
                message("Where should the audio start? The current time cursor is at "
                        + String.format(Locale.ROOT, "%.2f s.", cursorTime)), QUESTION_WIDTH,
                List.of(beginning, cancel, cursor));
        CompletableFuture<AudioPlacement> answer = new CompletableFuture<>();
        if (!layer.show(dialog, button -> answer.complete(button == beginning ? AudioPlacement.BEGINNING
                : button == cursor ? AudioPlacement.CURSOR : AudioPlacement.CANCEL))) {
            answer.complete(AudioPlacement.CANCEL);
        }
        return answer;
    }

    @Override
    public CompletableFuture<CloseChoice> confirmClose(String documentTitle) {
        ButtonType save = new ButtonType("Save", ButtonData.YES);
        // macOS sets the button that throws the changes away apart, at the left
        ButtonType discard = new ButtonType("Don't Save", MenuBarFactory.MAC ? ButtonData.LEFT : ButtonData.NO);
        ButtonType cancel = new ButtonType("Cancel", ButtonData.CANCEL_CLOSE);
        DialogPane.Dialog<Void> dialog = layer.dialog(DialogPane.Type.CONFIRMATION,
                "Save the changes to \"" + documentTitle + "\"?",
                message("Your changes will be lost if you don't save them."), QUESTION_WIDTH,
                List.of(discard, cancel, save));
        CompletableFuture<CloseChoice> choice = new CompletableFuture<>();
        if (!layer.show(dialog, button -> choice.complete(
                button == save ? CloseChoice.SAVE : button == discard ? CloseChoice.DISCARD : CloseChoice.CANCEL))) {
            choice.complete(CloseChoice.CANCEL);
        }
        return choice;
    }

    @Override
    public CompletableFuture<Boolean> confirmRevert(String documentTitle) {
        ButtonType revert = new ButtonType("Revert", ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Cancel", ButtonData.CANCEL_CLOSE);
        DialogPane.Dialog<Void> dialog = layer.dialog(DialogPane.Type.WARNING,
                "Revert \"" + documentTitle + "\" to the saved file?",
                message("All changes since the last save will be lost."), QUESTION_WIDTH, List.of(cancel, revert));
        CompletableFuture<Boolean> answer = new CompletableFuture<>();
        if (!layer.show(dialog, button -> answer.complete(button == revert))) {
            answer.complete(false);
        }
        return answer;
    }

    @Override
    public void showAbout() {
        Label name = new Label("AnimatorFX");
        name.getStyleClass().add("about-name");
        Label version = new Label("Version " + version());
        version.getStyleClass().add("about-version");
        Label description = message("An animation editor for JavaFX. Documents play back with the"
                + " dependency-free animatorfx-player library.");
        Label runtime = new Label("Java " + System.getProperty("java.version") + "  ·  JavaFX "
                + System.getProperty("javafx.runtime.version"));
        runtime.getStyleClass().addAll("about-runtime", "mono");
        HBox heading = new HBox(16, image("app-icon.png", 64), new VBox(2, name, version));
        heading.setAlignment(Pos.CENTER_LEFT);
        Label copyright = message("Copyright © 2026 DLSC Software & Consulting GmbH");
        copyright.getStyleClass().add("about-copyright");
        ImageView logo = image("dlsc-logo.png", 190);
        logo.setId("about-company-logo");
        StackPane logoBackground = new StackPane(logo);
        logoBackground.getStyleClass().add("about-logo");
        Label linkStatus = message("");
        linkStatus.getStyleClass().add("about-link-status");
        linkStatus.setManaged(false);
        linkStatus.visibleProperty().bind(linkStatus.managedProperty());
        HBox links = new HBox(12,
                link("DLSC", "about-company-link", "https://www.dlsc.com", linkStatus),
                link("Product website", "about-product-link",
                        "https://dlsc-software-consulting-gmbh.github.io/AnimatorFX/", linkStatus),
                link("GitHub", "about-repository-link", "https://github.com/dlemmermann/AnimatorFX", linkStatus));
        links.getStyleClass().add("about-links");
        Button licenses = new Button("Dependency Licenses");
        licenses.setId("about-licenses");
        VBox content = new VBox(heading, description, runtime, logoBackground, copyright, links, linkStatus, licenses);
        content.getStyleClass().add("about");
        StackPane dialogContent = new StackPane(content);
        ButtonType close = new ButtonType("Close", ButtonData.CANCEL_CLOSE);
        DialogPane.Dialog<Void> dialog = layer.dialog(DialogPane.Type.INFORMATION, "About AnimatorFX", dialogContent,
                LIST_WIDTH, List.of(close));
        licenses.setOnAction(event -> {
            TextArea notices = new TextArea(dependencyLicenses());
            notices.setId("dependency-licenses");
            notices.setEditable(false);
            notices.setWrapText(true);
            notices.setPrefRowCount(16);
            notices.getStyleClass().add("mono");
            Button back = new Button("Back");
            back.setId("about-back");
            back.setOnAction(e -> {
                dialogContent.getChildren().setAll(content);
                licenses.requestFocus();
            });
            VBox licenseView = new VBox(12, message("Third-party dependencies and their licenses"), notices, back);
            licenseView.getStyleClass().add("about-licenses");
            dialogContent.getChildren().setAll(licenseView);
            back.requestFocus();
        });
        dialog.getStyleClass().add(DialogLayer.NO_ICON);
        dialog.setShowHeader(false);
        showMessage(dialog, close);
    }

    private static ImageView image(String name, double width) {
        ImageView image = new ImageView();
        try (InputStream in = SystemDialogs.class.getResourceAsStream(RESOURCES + name)) {
            if (in != null) {
                image.setImage(new Image(in));
            }
        } catch (IOException e) {
            // The dialog remains usable without the image.
        }
        image.setFitWidth(width);
        image.setPreserveRatio(true);
        image.setSmooth(true);
        return image;
    }

    private static Hyperlink link(String text, String id, String address, Label status) {
        Hyperlink link = new Hyperlink(text);
        link.setId(id);
        link.setTooltip(new Tooltip(address));
        link.setOnAction(event -> {
            try {
                if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    throw new UnsupportedOperationException();
                }
                Desktop.getDesktop().browse(URI.create(address));
                status.setManaged(false);
            } catch (IOException | UnsupportedOperationException | SecurityException ex) {
                status.setText("Unable to open the browser. Visit " + address);
                status.setManaged(true);
            }
        });
        return link;
    }

    private static String dependencyLicenses() {
        StringBuilder text = new StringBuilder("Third-party components are copyright their respective authors. "
                + "See the project links for complete copyright and license details.\n\n");
        String inventory = resourceText("/animatorfx-third-party.txt",
                "The dependency inventory is unavailable in this build.");
        text.append(inventory);
        String index = resourceText("/animatorfx-notice-index.txt", "");
        if (!index.isBlank()) {
            text.append("\n\nCopyright and license notices included by dependencies:\n");
            for (String path : index.lines().filter(line -> !line.isBlank()).toList()) {
                text.append("\n--- ").append(path).append(" ---\n");
                text.append(resourceText("/animatorfx-notices/" + path, "Notice unavailable."));
                text.append('\n');
            }
        }
        appendSupplement(text, inventory, "io.github.mkpaz:atlantafx-base:3.0.0",
                "AtlantaFX 3.0.0", "atlantafx-3.0.0.txt",
                "https://github.com/mkpaz/atlantafx/blob/v3.0.0/LICENSE");
        appendSupplement(text, inventory, "com.knuddels:jtokkit:1.1.0",
                "JTokkit 1.1.0", "jtokkit-1.1.0.txt",
                "https://github.com/knuddelsgmbh/jtokkit/blob/1.1.0/LICENSE");
        appendSupplement(text, inventory, "net.synedra:validatorfx:0.6.1",
                "ValidatorFX 0.6.1", "validatorfx-0.6.1.txt",
                "https://github.com/effad/ValidatorFX/blob/v0.6.1/LICENSE");
        if (inventory.contains("org.openjfx:javafx-controls:27.")) {
            text.append("\nOpenJFX source files contain individual copyright notices; for example, ")
                    .append("javafx.scene.control.Button: Copyright (c) 2010, 2021, Oracle and/or its affiliates.\n")
                    .append("https://github.com/openjdk/jfx/blob/jfx27/modules/javafx.controls/src/main/java/")
                    .append("javafx/scene/control/Button.java\n");
        }
        appendSupplement(text, inventory, "org.openjfx:javafx-controls:27.",
                "OpenJFX 27 GPLv2 with Classpath exception", "openjfx-27.txt",
                "https://github.com/openjdk/jfx/blob/jfx27/LICENSE");
        return text.toString();
    }

    private static void appendSupplement(StringBuilder text, String inventory, String dependency,
                                         String title, String file, String source) {
        if (inventory.contains(dependency)) {
            text.append("\n--- ").append(title).append(" ---\n").append(source).append('\n');
            text.append(resourceText(RESOURCES + "third-party/" + file, "Notice unavailable.")).append('\n');
        }
    }

    private static String resourceText(String path, String fallback) {
        try (InputStream in = SystemDialogs.class.getResourceAsStream(path)) {
            return in == null ? fallback : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return fallback;
        }
    }

    @Override
    public void showWarnings(String title, List<String> lines) {
        TextArea text = new TextArea(String.join("\n", lines));
        text.setId("import-warnings");
        text.getStyleClass().add("mono");
        text.setEditable(false);
        text.setWrapText(true);
        text.setPrefRowCount(Math.clamp(lines.size() + 1, 6, 16));
        VBox content = new VBox(message(title), text);
        content.getStyleClass().add("warnings");

        Button copy = new Button("Copy");
        copy.setId("import-warnings-copy");
        PauseTransition copied = new PauseTransition(Duration.seconds(1.5));
        copied.setOnFinished(e -> copy.setText("Copy"));
        copy.setOnAction(e -> {
            ClipboardContent clip = new ClipboardContent();
            clip.putString(text.getText());
            Clipboard.getSystemClipboard().setContent(clip);
            copy.setText("Copied");
            copied.playFromStart();
        });

        ButtonType close = new ButtonType("Close", ButtonData.CANCEL_CLOSE);
        DialogPane.Dialog<Void> dialog = layer.dialog(DialogPane.Type.WARNING, "Import Warnings", content,
                LIST_WIDTH, List.of(close));
        dialog.setExtras(copy);
        showMessage(dialog, close);
    }

    /** Shows a dialog whose only way out is the Close button, which Enter presses too. */
    private void showMessage(DialogPane.Dialog<Void> dialog, ButtonType close) {
        if (layer.show(dialog, button -> {
        })) {
            dialog.getButton(close).setDefaultButton(true);
        }
    }

    private static Label message(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("message");
        label.setWrapText(true);
        return label;
    }

    /** The version of the build; the resource is filtered by Maven. */
    static String version() {
        Properties build = new Properties();
        try (InputStream in = SystemDialogs.class.getResourceAsStream(RESOURCES + "build.properties")) {
            if (in != null) {
                build.load(in);
            }
        } catch (IOException e) {
            // unknown then
        }
        return build.getProperty("version", "unknown");
    }

    private FileChooser chooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(AFX);
        if (lastDirectory != null && Files.isDirectory(lastDirectory)) {
            chooser.setInitialDirectory(lastDirectory.toFile());
        }
        return chooser;
    }

    private Optional<Path> remember(File file) {
        if (file == null) {
            return Optional.empty();
        }
        Path path = file.toPath();
        lastDirectory = path.toAbsolutePath().getParent();
        return Optional.of(path);
    }
}
