package com.dlsc.animatorfx.samples;

import com.dlsc.animatorfx.model.io.AnimationFile;
import com.dlsc.animatorfx.player.AnimationPlayer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Slider;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Launcher for the animation samples and interactive demonstrations.
 */
public final class SampleBrowser extends BorderPane {

    private record Sample(String id, String title, String category, String description, String animation) { }

    private record Demo(Node content, AnimationPlayer player, Runnable dispose) { }

    private static final List<Sample> SAMPLES = List.of(
            new Sample("loader", "Loader", "Animation", "A looping loading indicator.",
                    "loader"),
            new Sample("success", "Success", "Animation", "A confirmation animation with markers and sound.",
                    "success"),
            new Sample("morph", "Morph", "Animation", "Animated shape and color changes.",
                    "morph"),
            new Sample("card", "Card", "Animation", "A card with live JavaFX controls embedded in slots.",
                    "card"),
            new Sample("orbit", "Orbit", "Animation", "Objects moving along an orbital path.",
                    "orbit"),
            new Sample("in-place", "In-place binding", "Interactive", "Animate a button in its existing layout.",
                    Samples.ATTENTION),
            new Sample("live-elements", "Live elements", "Interactive", "Interact with named animation layers.",
                    Samples.LIVE_ELEMENTS),
            new Sample("login", "Interactive login", "Interactive", "Explore a simulated login and recovery flow.",
                    "login"),
            new Sample("state-machine", "Download state machine", "Interactive", "Control a six-state download workflow.",
                    Samples.DOWNLOAD_WORKFLOW),
            new Sample("smart-home", "Smart home", "Interactive",
                    "Four state machines: a mode drives the light, thermostat and lock.", Samples.SMART_HOME),
            new Sample("music-player", "Music player", "Interactive",
                    "Three state machines: playback spins the vinyl, the like button is independent.",
                    Samples.MUSIC_PLAYER));

    private final ListView<String> list = new ListView<>();
    private final List<Stage> windows = new ArrayList<>();
    private final Map<String, Image> previews = new HashMap<>();
    private final CheckBox dark = new CheckBox("Dark backdrop");
    private final BooleanProperty muted = new SimpleBooleanProperty(this, "muted");
    private final DoubleProperty volume = new SimpleDoubleProperty(this, "volume", 1);
    private final ObjectProperty<Consumer<AnimationFile>> onOpenInEditor =
            new SimpleObjectProperty<>(this, "onOpenInEditor");

    public SampleBrowser() {
        this(false);
    }

    /**
     * @param muted whether the application starts with its sound switched off
     */
    public SampleBrowser(boolean muted) {
        this.muted.set(muted);
        getStylesheets().add(SampleBrowser.class.getResource("sample.css").toExternalForm());
        getStyleClass().add("sample-launcher");

        Label subtitle = new Label("Select a sample and click Run, or double-click it.");
        subtitle.getStyleClass().add("launcher-subtitle");
        VBox heading = new VBox(subtitle);
        heading.setPadding(new Insets(12, 24, 12, 24));
        setTop(heading);

        list.setId("samples");
        list.getItems().setAll(SAMPLES.stream().map(Sample::id).toList());
        SAMPLES.forEach(sample -> previews.put(sample.id(), preview(sample.id())));
        list.setCellFactory(ignored -> new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    Sample sample = sample(item);
                    Label name = new Label(sample.title() + "  ·  " + sample.category());
                    name.getStyleClass().add("sample-name");
                    Label description = new Label(sample.description());
                    description.getStyleClass().add("sample-description");
                    description.setWrapText(true);
                    VBox text = new VBox(5, name, description);
                    text.setAlignment(Pos.CENTER_LEFT);
                    text.setMinWidth(0);
                    HBox.setHgrow(text, Priority.ALWAYS);
                    ImageView preview = new ImageView(previews.get(item));
                    preview.getStyleClass().add("sample-preview");
                    preview.setFitWidth(120);
                    preview.setFitHeight(80);
                    StackPane frame = new StackPane(preview);
                    frame.getStyleClass().add("sample-preview-frame");
                    frame.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
                    HBox row = new HBox(14, frame, text);
                    row.setAlignment(Pos.CENTER_LEFT);
                    setGraphic(row);
                }
            }
        });
        list.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2
                    && event.getTarget() instanceof Node node && cellFor(node) != null
                    && !cellFor(node).isEmpty()) {
                openSelected();
            }
        });
        list.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                openSelected();
                event.consume();
            }
        });
        BorderPane.setMargin(list, new Insets(0, 24, 12, 24));
        setCenter(list);

        CheckBox mute = new CheckBox("Mute");
        mute.setId("global-mute");
        mute.selectedProperty().bindBidirectional(this.muted);
        Slider sound = new Slider(0, 1, 1);
        sound.setId("global-volume");
        sound.setPrefWidth(100);
        sound.valueProperty().bindBidirectional(volume);
        sound.disableProperty().bind(this.muted);
        dark.setId("dark");
        dark.setSelected(true);
        Button edit = new Button("Open in AnimatorFX");
        edit.setId("open-sample-in-editor");
        edit.visibleProperty().bind(onOpenInEditor.isNotNull());
        edit.managedProperty().bind(edit.visibleProperty());
        edit.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
        edit.setOnAction(event -> openSelectedInEditor());
        Button run = new Button("Run Sample");
        run.setId("run-sample");
        run.setDefaultButton(true);
        run.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
        run.setOnAction(event -> openSelected());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = new HBox(12, mute, sound, dark, spacer, edit, run);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.setPadding(new Insets(4, 24, 20, 24));
        setBottom(footer);
        list.getSelectionModel().selectFirst();
    }

    private static ListCell<?> cellFor(Node node) {
        while (node != null && !(node instanceof ListCell<?>)) {
            node = node.getParent();
        }
        return (ListCell<?>) node;
    }

    private static Sample sample(String id) {
        return SAMPLES.stream().filter(sample -> sample.id().equals(id)).findFirst().orElseThrow();
    }

    private static Demo createDemo(String id) {
        Node content;
        AnimationPlayer player;
        Runnable dispose;
        switch (id) {
            case "in-place" -> {
                InPlaceDemo demo = new InPlaceDemo();
                demo.setId("in-place-demo");
                content = new StackPane(demo);
                content.getStyleClass().add("sample-stage");
                player = demo.getPlayer();
                dispose = () -> {
                    player.unbind("target");
                    player.dispose();
                };
            }
            case "live-elements" -> {
                LiveElementsDemo demo = new LiveElementsDemo();
                content = demo;
                player = demo.getPlayer();
                dispose = demo::dispose;
            }
            case "login" -> {
                LoginDemo demo = new LoginDemo();
                content = demo;
                player = demo.getPlayer();
                dispose = demo::dispose;
            }
            case "state-machine" -> {
                StateMachineDemo demo = new StateMachineDemo();
                content = demo;
                player = demo.getPlayer();
                dispose = demo::dispose;
            }
            case "smart-home" -> {
                SmartHomeDemo demo = new SmartHomeDemo();
                content = demo;
                player = demo.getPlayer();
                dispose = demo::dispose;
            }
            case "music-player" -> {
                MusicPlayerDemo demo = new MusicPlayerDemo();
                content = demo;
                player = demo.getPlayer();
                dispose = demo::dispose;
            }
            default -> {
                SampleShowcase demo = new SampleShowcase(id, Samples.load(id));
                demo.setId("sample-showcase");
                content = demo;
                player = demo.getView().getPlayer();
                dispose = demo::dispose;
            }
        }
        return new Demo(content, player, dispose);
    }

    private static Image preview(String id) {
        Demo demo = createDemo(id);
        demo.player().setMuted(true);
        demo.player().pause();
        double time = switch (id) {
            case "success", "card" -> 2;
            case "login" -> 5;
            // every machine already shows its initial state
            case "smart-home", "music-player" -> Double.NaN;
            default -> 0.6;
        };
        if (!Double.isNaN(time)) {
            demo.player().seek(time);
        }
        StackPane root = new StackPane(demo.content());
        root.getStylesheets().add(SampleBrowser.class.getResource("sample.css").toExternalForm());
        double width = id.equals("login") ? 1200 : 900;
        double height = width * 2 / 3;
        Scene scene = new Scene(root, width, height);
        try {
            root.resize(width, height);
            root.applyCss();
            root.layout();
            SnapshotParameters parameters = new SnapshotParameters();
            parameters.setFill(Color.web("#0f172a"));
            if (id.equals("in-place")) {
                Node button = root.lookup("#in-place-button");
                Bounds bounds = button.getBoundsInParent();
                parameters.setViewport(new Rectangle2D(
                        bounds.getMinX() + (bounds.getWidth() - 120) / 2,
                        bounds.getMinY() + (bounds.getHeight() - 80) / 2,
                        120, 80));
                return button.snapshot(parameters, null);
            }
            parameters.setTransform(Transform.scale(120 / width, 80 / height));
            return root.snapshot(parameters, null);
        } finally {
            demo.player().stop();
            demo.dispose().run();
            root.getChildren().clear();
            scene.setRoot(new StackPane());
        }
    }

    private void openSelectedInEditor() {
        String id = list.getSelectionModel().getSelectedItem();
        Consumer<AnimationFile> handler = getOnOpenInEditor();
        if (id != null && handler != null) {
            handler.accept(Samples.load(sample(id).animation()));
        }
    }

    private void openSelected() {
        String id = list.getSelectionModel().getSelectedItem();
        if (id == null) {
            return;
        }
        Sample sample = sample(id);
        Demo demo = createDemo(id);
        Node content = demo.content();
        AnimationPlayer player = demo.player();
        player.mutedProperty().bindBidirectional(muted);
        player.volumeProperty().bindBidirectional(volume);

        Label title = new Label(sample.title());
        title.getStyleClass().add("demo-title");
        Label description = new Label(sample.description());
        description.getStyleClass().add("launcher-subtitle");
        VBox heading = new VBox(3, title, description);
        heading.setPadding(new Insets(12, 16, 12, 16));
        Stage window = new Stage();
        HeaderBar header = SampleApp.extend(window, "AnimatorFX - " + sample.title());
        BorderPane root = new BorderPane(content);
        root.getStyleClass().add("sample-window");
        root.setTop(new VBox(header, heading));
        root.getStylesheets().add(SampleBrowser.class.getResource("sample.css").toExternalForm());
        ChangeListener<Boolean> backdrop = (observable, old, selected) -> {
            if (selected) {
                root.getStyleClass().remove("light");
            } else if (!root.getStyleClass().contains("light")) {
                root.getStyleClass().add("light");
            }
        };
        backdrop.changed(dark.selectedProperty(), !dark.isSelected(), dark.isSelected());
        dark.selectedProperty().addListener(backdrop);

        window.initOwner(getScene().getWindow());
        window.setScene(new Scene(root, id.equals("login") ? 1200 : 900, id.equals("login") ? 800 : 640));
        // the same theme colours as the launcher: the editor's theme, or the standalone fallback
        window.getScene().getStylesheets().setAll(getScene().getStylesheets());
        windows.add(window);
        window.setOnHidden(event -> {
            windows.remove(window);
            dark.selectedProperty().removeListener(backdrop);
            player.mutedProperty().unbindBidirectional(muted);
            player.volumeProperty().unbindBidirectional(volume);
            player.stop();
            demo.dispose().run();
        });
        window.show();
    }

    public ListView<String> getList() {
        return list;
    }

    /** Whether the sound of every sample is switched off. */
    public final BooleanProperty mutedProperty() {
        return muted;
    }

    public final boolean isMuted() {
        return muted.get();
    }

    public final void setMuted(boolean value) {
        muted.set(value);
    }

    /** The volume of every sample, from 0 to 1. */
    public final DoubleProperty volumeProperty() {
        return volume;
    }

    public final double getVolume() {
        return volume.get();
    }

    public final void setVolume(double value) {
        volume.set(value);
    }

    /**
     * Receives the animation of the selected sample when the user asks to edit it. The launcher offers
     * this only while a handler is set, as the AnimatorFX editor does.
     */
    public final ObjectProperty<Consumer<AnimationFile>> onOpenInEditorProperty() {
        return onOpenInEditor;
    }

    public final Consumer<AnimationFile> getOnOpenInEditor() {
        return onOpenInEditor.get();
    }

    public final void setOnOpenInEditor(Consumer<AnimationFile> value) {
        onOpenInEditor.set(value);
    }

    /** Closes all demo windows and releases their players. */
    public void dispose() {
        List.copyOf(windows).forEach(Stage::close);
    }
}
