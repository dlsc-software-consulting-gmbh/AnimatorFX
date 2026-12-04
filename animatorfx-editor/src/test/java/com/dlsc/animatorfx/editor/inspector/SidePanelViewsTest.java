package com.dlsc.animatorfx.editor.inspector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dlsc.animatorfx.editor.canvas.tools.NewLayers;
import com.dlsc.animatorfx.editor.audio.TestSounds;
import com.dlsc.animatorfx.editor.audio.WaveformCache;
import com.dlsc.animatorfx.editor.inspector.fields.ColorField;
import com.dlsc.animatorfx.editor.inspector.fields.NumberField;
import com.dlsc.animatorfx.editor.inspector.fields.TextValueField;
import com.dlsc.animatorfx.editor.timeline.Markers;
import com.dlsc.animatorfx.editor.ui.EditorUiTest;
import com.dlsc.animatorfx.editor.ui.PngEncoder;
import com.dlsc.animatorfx.editor.ui.SidePanel;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.ImageLayer;
import com.dlsc.animatorfx.model.Marker;
import com.dlsc.animatorfx.model.Rgba;
import com.dlsc.animatorfx.model.Vec2;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.image.ImageView;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Clipboard;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.PickResult;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.robot.Robot;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

/** The Assets and Document tabs. */
class SidePanelViewsTest extends EditorUiTest {

    private AssetsView assets;
    private DocumentView documentView;

    @BeforeEach
    void tabs() {
        assets = window.getSidePanel().getAssets();
        documentView = window.getSidePanel().getDocumentView();
    }

    private void showTab(String id) {
        run(() -> window.getSidePanel().setActiveTab(id));
        layout();
    }

    private Path png(String name, int width, int height) throws IOException {
        WritableImage image = fx(() -> {
            WritableImage out = new WritableImage(width, height);
            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) {
                    out.getPixelWriter().setColor(x, y, Color.CORAL);
                }
            }
            return out;
        });
        Path file = dir.resolve(name);
        Files.write(file, PngEncoder.encode(image));
        return file;
    }

    private void type(TextField field, String text) {
        run(() -> {
            field.requestFocus();
            field.setText(text);
            Event.fireEvent(field, new ActionEvent());
        });
        layout();
    }

    private List<Node> assetRows() {
        return fx(() -> List.copyOf(((Pane) assets.lookup("#" + AssetsView.LIST_ID)).getChildren()));
    }

    // ------------------------------------------------------------------ assets

    @Test
    void waveformProgressPreservesAssetRowsAndTheirHoverState() throws Exception {
        showTab(SidePanel.ASSETS);
        Path file = png("image.png", 40, 20);
        run(() -> {
            assets.addFiles(List.of(file));
            doc.addAsset(new Asset("snd", Asset.Kind.AUDIO, "assets/snd.wav", "chime.wav"),
                    TestSounds.chimes(0.5));
        });
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS,
                () -> fx(() -> assets.lookup(".asset-waveform") != null));
        layout();
        List<Node> rows = assetRows();
        Node row = rows.getFirst();
        Node preview = fx(() -> row.lookup(".asset-preview"));
        Robot robot = fx(Robot::new);
        Bounds screen = fx(() -> row.localToScreen(row.getBoundsInLocal()));
        run(() -> robot.mouseMove(screen.getMinX() + 2, screen.getCenterY()));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(fx(row::isHover));

        int revision = fx(() -> WaveformCache.shared().getRevision());
        byte[] otherSound = TestSounds.chimes(0.25);
        run(() -> WaveformCache.shared().waveform(otherSound, "wav"));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS,
                () -> fx(() -> WaveformCache.shared().getRevision() > revision));

        assertEquals(rows, assetRows(), "Background waveform updates must not replace asset rows");
        assertEquals(preview, fx(() -> row.lookup(".asset-preview")));
        assertTrue(fx(row::isHover), "The hovered row must stay attached and highlighted");
    }

    @Test
    void imagePreviewOpensInAnOwnedResizableWindow() throws IOException {
        showTab(SidePanel.ASSETS);
        Path file = png("preview.png", 40, 20);
        run(() -> assets.addFiles(List.of(file)));
        layout();

        Node row = assetRows().getFirst();
        ButtonBase view = (ButtonBase) row.lookup(".asset-preview");
        assertNotNull(view);
        run(view::fire);
        Stage preview = fx(() -> Window.getWindows().stream()
                .filter(Stage.class::isInstance).map(Stage.class::cast)
                .filter(stage -> stage.getOwner() == window.getStage() && stage.isShowing())
                .findFirst().orElseThrow());
        try {
            assertTrue(fx(preview::isResizable));
            ImageView image = fx(() -> (ImageView) preview.getScene().lookup(".asset-preview-image"));
            assertNotNull(image);
            assertEquals(40, image.getImage().getWidth());
            assertEquals(20, image.getImage().getHeight());
            assertTrue(image.isPreserveRatio());
        } finally {
            run(preview::close);
        }
    }

    @Test
    void droppingAssetsLeavesTheSystemClipboardUsable() throws IOException {
        Path file = png("clipboard.png", 4, 4);
        run(() -> {
            ClipboardContent content = new ClipboardContent();
            content.putString("clipboard before the drop");
            Clipboard.getSystemClipboard().setContent(content);
        });

        dropFiles(lookup("#assets"), List.of(file), true);

        assertEquals("clipboard before the drop", fx(() -> Clipboard.getSystemClipboard().getString()));
    }

    @Test
    void droppingOnTheAssetsTabAddsAnAssetAndSelectsTheTab() throws IOException {
        Path file = png("dropped.png", 40, 20);
        assertEquals(SidePanel.INSPECTOR, fx(() -> window.getSidePanel().getActiveTab()));

        Node header = lookup("#assets");
        Node label = fx(() -> header.lookup(".tab-label"));
        assertNotNull(label);
        dropFiles(label, List.of(file), true);

        assertEquals(SidePanel.ASSETS, fx(() -> window.getSidePanel().getActiveTab()));
        assertEquals(List.of("dropped.png"), doc.getAnimation().assets().stream().map(Asset::name).toList());
        assertTrue(doc.getAnimation().layers().isEmpty());
        run(doc::undo);
        assertTrue(doc.getAnimation().assets().isEmpty());
    }

    @Test
    void droppingOnTheAssetsViewUsesTheExistingValidation() throws IOException {
        showTab(SidePanel.ASSETS);
        Path image = png("valid.png", 4, 4);
        Path invalid = dir.resolve("notes.txt");
        Files.writeString(invalid, "not an asset");

        dropFiles(fx(() -> assets.lookup("#" + AssetsView.ADD_ID)), List.of(image, invalid), true);

        assertEquals(List.of("valid.png"), doc.getAnimation().assets().stream().map(Asset::name).toList());
        assertTrue(fx(assets::getMessage).contains("notes.txt"));
        assertTrue(doc.getAnimation().layers().isEmpty());
    }

    @Test
    void droppingAudioOnTheAssetsViewDoesNotCreateALayer() throws Exception {
        showTab(SidePanel.ASSETS);
        Path sound = dir.resolve("tone.wav");
        Files.write(sound, TestSounds.tone(0.5, 0.2));

        dropFiles(fx(() -> assets.lookup("#" + AssetsView.ADD_ID)), List.of(sound), true);

        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> fx(() -> !doc.getAnimation().assets().isEmpty()));
        assertEquals(Asset.Kind.AUDIO, fx(() -> doc.getAnimation().assets().getFirst().kind()));
        assertTrue(doc.getAnimation().layers().isEmpty());
        run(doc::undo);
        assertTrue(doc.getAnimation().assets().isEmpty());
    }

    @Test
    void droppingAFileSystemRootReportsAnUnsupportedAsset() {
        showTab(SidePanel.ASSETS);

        dropFiles(fx(() -> assets.lookup("#" + AssetsView.ADD_ID)), List.of(dir.getRoot()), true);

        assertTrue(fx(assets::getMessage).contains(dir.getRoot().toString()));
        assertTrue(doc.getAnimation().assets().isEmpty());
    }

    @Test
    void droppingOnAnotherTabKeepsTheWindowImportBehavior() throws IOException {
        Path file = dir.resolve("other-tab.svg");
        Files.writeString(file, "<svg xmlns='http://www.w3.org/2000/svg' width='40' height='20'>"
                + "<rect width='40' height='20'/></svg>");

        dropFiles(lookup("#inspector"), List.of(file), true);

        assertEquals(SidePanel.INSPECTOR, fx(() -> window.getSidePanel().getActiveTab()));
        assertTrue(doc.getAnimation().assets().isEmpty());
        assertNotSame(doc, fx(() -> window.getWorkspace().getActiveDocument()));
    }

    @Test
    void droppingOnAssetsWithoutADocumentIsRejected() throws IOException {
        Path file = png("no-document.png", 4, 4);
        run(() -> window.getWorkspace().remove(doc));

        dropFiles(lookup("#assets"), List.of(file), false);

        assertTrue(doc.getAnimation().assets().isEmpty());
    }

    private void dropFiles(Node target, List<Path> paths, boolean completed) {
        AtomicBoolean pressed = new AtomicBoolean();
        AtomicReference<Dragboard> dragboard = new AtomicReference<>();
        Node source = fx(() -> {
            Label label = new Label("Drag files");
            label.setStyle("-fx-background-color: white; -fx-padding: 12;");
            label.setMaxSize(javafx.scene.layout.Region.USE_PREF_SIZE, javafx.scene.layout.Region.USE_PREF_SIZE);
            label.setOnMousePressed(event -> pressed.set(true));
            label.setOnMouseDragged(event -> event.setDragDetect(true));
            label.setOnDragDetected(event -> {
                // Headless Glass cannot start native DnD, so populate the board after detection.
                dragboard.set(label.startDragAndDrop(TransferMode.COPY));
                event.consume();
            });
            StackPane root = (StackPane) window.getScene().getRoot();
            root.getChildren().add(label);
            StackPane.setAlignment(label, Pos.CENTER_LEFT);
            root.applyCss();
            root.layout();
            return label;
        });
        Bounds from = fx(() -> source.localToScreen(source.getBoundsInLocal()));
        Robot robot = fx(Robot::new);
        try {
            run(() -> {
                robot.mouseMove(from.getCenterX(), from.getCenterY());
                robot.mousePress(MouseButton.PRIMARY);
            });
            WaitForAsyncUtils.waitForFxEvents();
            assertTrue(pressed.get(), "the test drag source was pressed");
            run(() -> robot.mouseMove(from.getCenterX() + 15, from.getCenterY() + 15));
            WaitForAsyncUtils.waitForFxEvents();
            assertNotNull(dragboard.get(), "the test drag started");
            run(() -> robot.mouseRelease(MouseButton.PRIMARY));
            WaitForAsyncUtils.waitForFxEvents();
            run(() -> {
                var content = new ClipboardContent();
                content.putFiles(paths.stream().map(Path::toFile).toList());
                assertTrue(dragboard.get().setContent(content));
                var pick = new PickResult(target, 1, 1);
                var drop = new DragEvent(source, target, DragEvent.DRAG_DROPPED, dragboard.get(), 1, 1, 1, 1,
                        TransferMode.COPY, source, target, pick);
                Event.fireEvent(target, drop);
                assertEquals(completed, drop.isDropCompleted());
            });
        } finally {
            run(() -> {
                robot.mouseRelease(MouseButton.PRIMARY);
                ((StackPane) window.getScene().getRoot()).getChildren().remove(source);
                // Headless Glass never sends native drag completion, which normally releases this global clipboard.
                try {
                    var release = Class.forName("com.sun.javafx.tk.quantum.QuantumClipboard")
                            .getDeclaredMethod("releaseCurrentDragboard");
                    release.setAccessible(true);
                    release.invoke(null);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError("Could not release the synthetic drag clipboard", e);
                }
            });
        }
        layout();
    }

    @Test
    void assetsAreAddedListedPlacedAndRemovedWithUndo() throws IOException {
        showTab(SidePanel.ASSETS);
        Path file = png("logo.png", 40, 20);
        run(() -> assets.setFilePicker(owner -> List.of(file)));
        run(() -> ((ButtonBase) assets.lookup("#" + AssetsView.ADD_ID)).fire());
        layout();
        assertEquals(1, doc.getAnimation().assets().size());
        Asset asset = doc.getAnimation().assets().get(0);
        assertEquals(Asset.Kind.IMAGE, asset.kind());
        assertEquals("logo.png", asset.name());
        assertNotNull(doc.getFileContent().assets().get(asset.id()));
        assertEquals("Add Asset", doc.getUndoName());
        assertEquals(1, assetRows().size());
        Label detail = (Label) assetRows().get(0).lookup(".asset-detail");
        assertTrue(detail.getText().startsWith("Image · "), detail.getText());
        assertTrue(detail.getText().endsWith("KB · unused"), detail.getText());

        // place it on the canvas: an image layer of the natural size in the middle
        run(() -> ((ButtonBase) assetRows().get(0).lookup(".asset-place")).fire());
        layout();
        ImageLayer layer = assertInstanceOf(ImageLayer.class, doc.getAnimation().layers().get(0));
        assertEquals(asset.id(), layer.assetId());
        assertEquals(40, layer.width(), 1e-9);
        assertEquals(new Vec2(400, 300), layer.base().transform().position().at(0));
        assertEquals(List.of(layer.id()), selection());
        assertTrue(fx(detail::getText).endsWith("used 1×"));

        // in use: removing is refused with a message
        run(() -> ((ButtonBase) assetRows().get(0).lookup(".asset-remove")).fire());
        assertEquals(1, doc.getAnimation().assets().size());
        assertTrue(fx(assets::getMessage).contains("logo.png"));
        assertTrue(fx(assets::getMessage).contains("1 layer"));
        com.dlsc.animatorfx.editor.doc.RoundTrip.of(doc.getFileContent());

        run(() -> doc.undo());
        layout();
        run(() -> ((ButtonBase) assetRows().get(0).lookup(".asset-remove")).fire());
        layout();
        assertEquals(0, doc.getAnimation().assets().size());
        assertTrue(doc.getFileContent().assets().isEmpty());
        assertNull(fx(assets::getMessage));
        assertEquals("Remove Asset", doc.getUndoName());
        com.dlsc.animatorfx.editor.doc.RoundTrip.of(doc.getFileContent());
        assertEquals(0, assetRows().size());
        run(() -> doc.undo());
        layout();
        assertEquals(1, doc.getAnimation().assets().size());
        assertNotNull(doc.getFileContent().assets().get(asset.id()), "undo brings the bytes back");
        assertEquals(1, assetRows().size());
    }

    @Test
    void filesThatAreNoImagesOrFontsAreRefusedWithAMessage() throws IOException {
        Path text = dir.resolve("notes.txt");
        Files.writeString(text, "hello");
        Path fake = dir.resolve("broken.png");
        Files.writeString(fake, "not a png");
        Path font = dir.resolve("broken.ttf");
        Files.writeString(font, "not a font");
        run(() -> assets.addFiles(List.of(text, fake, font, dir.resolve("missing.png"))));
        assertEquals(0, doc.getAnimation().assets().size());
        String message = fx(assets::getMessage);
        assertTrue(message.contains("notes.txt"), message);
        assertTrue(message.contains("broken.png cannot be read as an image"), message);
        assertTrue(message.contains("broken.ttf cannot be read as a font"), message);
        assertTrue(message.contains("missing.png"), message);
        assertFalse(doc.isCanUndo());
    }

    // ------------------------------------------------------------------ document

    @Test
    void theDocumentTabEditsTheSettings() {
        showTab(SidePanel.DOCUMENT);
        type(lookup("#" + DocumentView.NAME_ID), "Checkout");
        assertEquals("Checkout", doc.getAnimation().name());
        assertEquals("Rename Document", doc.getUndoName());
        NumberField width = lookup("#" + DocumentView.WIDTH_ID);
        assertEquals("800", fx(width::getText));
        type(width, "400");
        type(lookup("#" + DocumentView.HEIGHT_ID), "240");
        assertEquals(400, doc.getAnimation().width(), 1e-9);
        assertEquals(240, doc.getAnimation().height(), 1e-9);
        NumberField frameRate = lookup("#" + DocumentView.FRAME_RATE_ID);
        assertEquals("60 fps", fx(frameRate::getText));
        type(frameRate, "30");
        assertEquals(30, doc.getAnimation().frameRate(), 1e-9);
        type(frameRate, "24fps");
        assertEquals(24, doc.getAnimation().frameRate(), 1e-9);

        ColorField background = lookup("#" + DocumentView.BACKGROUND_ID);
        assertEquals("#00000000", fx(() -> background.getHexField().getText()), "transparent");
        type(background.getHexField(), "#101820");
        assertEquals(Rgba.parse("#101820"), doc.getAnimation().background());
        run(doc::undo);
        layout();
        assertEquals("#00000000", fx(() -> background.getHexField().getText()));
    }

    @Test
    void shorteningTheDurationDeletesNothing() {
        add(rect("a", 0, 0, 10, 10));
        execute(com.dlsc.animatorfx.editor.doc.Commands.setValueAt("a", "opacity", 2.5, 0.5, true));
        showTab(SidePanel.DOCUMENT);
        NumberField duration = lookup("#" + DocumentView.DURATION_ID);
        assertEquals("3s", fx(duration::getText));
        type(duration, "1.5");
        assertEquals(1.5, doc.getAnimation().duration(), 1e-9);
        assertEquals(3.0, layer("a").base().outPoint(), 1e-9);
        assertEquals(2.5, keyframes("a", "opacity").get(0).time(), 1e-9);
        type(duration, "0");
        assertEquals(1 / 60.0, doc.getAnimation().duration(), 1e-9, "at least one frame");
    }

    @Test
    void theMarkerListStaysInSyncWithTheTimeline() {
        showTab(SidePanel.DOCUMENT);
        playhead(1.0);
        run(() -> ((ButtonBase) documentView.lookup("#" + DocumentView.ADD_MARKER_ID)).fire());
        layout();
        assertEquals(List.of(new Marker("marker1", 1.0, 1.5)), doc.getAnimation().markers());
        Pane list = (Pane) fx(() -> documentView.lookup("#" + DocumentView.MARKERS_ID));
        assertEquals(1, fx(() -> list.getChildren().size()));
        Node row = fx(() -> list.getChildren().get(0));
        TextValueField name = (TextValueField) row.lookup(".marker-name");
        List<Node> times = List.copyOf(row.lookupAll(".marker-time"));
        assertEquals("marker1", fx(name::getText));
        assertEquals("1s", fx(() -> ((NumberField) times.get(0)).getText()));

        // a change made in the timeline shows here, in the same row
        execute(Markers.setRange("Move Marker", "marker1", 0.25, 0.75));
        assertEquals("0.25s", fx(() -> ((NumberField) times.get(0)).getText()));
        assertEquals("0.75s", fx(() -> ((NumberField) times.get(1)).getText()));
        assertEquals(row, fx(() -> list.getChildren().get(0)));

        type((NumberField) times.get(1), "2");
        assertEquals(new Marker("marker1", 0.25, 2.0), doc.getAnimation().markers().get(0));
        type(name, "intro");
        assertEquals("intro", doc.getAnimation().markers().get(0).name());

        // names are unique
        execute(Markers.add(2.5));
        Node second = fx(() -> list.getChildren().get(1));
        TextValueField secondName = (TextValueField) second.lookup(".marker-name");
        run(() -> {
            secondName.requestFocus();
            secondName.setText("intro");
        });
        assertTrue(fx(() -> secondName.getError().isPresent()));
        run(() -> Event.fireEvent(secondName, new ActionEvent()));
        assertEquals("marker1", doc.getAnimation().markers().get(1).name());
        // a taken name is refused in the Document tab too: the document can be opened again
        com.dlsc.animatorfx.editor.doc.RoundTrip.of(doc.getAnimation());
        run(() -> canvas.requestFocus());

        run(() -> ((ButtonBase) second.lookup(".marker-remove")).fire());
        layout();
        assertEquals(1, doc.getAnimation().markers().size());
        assertEquals(1, fx(() -> list.getChildren().size()));
    }

    @Test
    void copyJavaSnippetPutsTheCodeForThisDocumentOnTheClipboard() {
        add(NewLayers.slot(doc.getAnimation(), "button", new Vec2(50, 50), new Vec2(80, 40)));
        execute(Markers.add(0));
        List<String> copied = new ArrayList<>();
        run(() -> documentView.setClipboard(copied::add));
        run(() -> ((ButtonBase) documentView.lookup("#" + DocumentView.COPY_SNIPPET_ID)).fire());
        assertEquals(1, copied.size());
        String code = copied.get(0);
        assertTrue(code.contains("public final class UntitledAnimation {"), code);
        assertTrue(code.contains("view.bind(\"button\", button);"));
        assertTrue(code.contains("view.playMarker(\"marker1\");"));
        assertTrue(code.contains("getResource(\"untitled.afx\")"));
        assertEquals(code, fx(documentView::getSnippet));
    }
}
