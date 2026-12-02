package com.dlsc.animatorfx.editor.ui;

import com.dlsc.animatorfx.model.io.AnimationIO;
import com.dlsc.animatorfx.player.AnimationPlayer;
import com.dlsc.animatorfx.player.AnimationView;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.io.IOException;

/**
 * A short, skippable introduction rendered by the same player as authored animations.
 * The editor must be ready before a skip can reveal it.
 */
public final class SplashScreen implements AutoCloseable {

    private static final String RESOURCES = "/com/dlsc/animatorfx/editor/";

    private final Stage stage;
    private final AnimationView artwork = new AnimationView();
    private final Label status = label("Preparing your workspace", "splash-status");
    private final PauseTransition prepareDelay = new PauseTransition(Duration.millis(80));
    private final PauseTransition introduction = new PauseTransition(Duration.seconds(4));
    private final FadeTransition fade;
    private Runnable reveal;
    private boolean introductionFinished;
    private boolean finishing;
    private boolean closed;

    public SplashScreen(Stage stage) {
        this.stage = stage;
        stage.initStyle(StageStyle.TRANSPARENT);
        stage.setTitle("Starting AnimatorFX");
        stage.setResizable(false);
        stage.getIcons().add(new Image(SplashScreen.class.getResource(RESOURCES + "app-icon.png").toExternalForm()));

        artwork.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        artwork.setMouseTransparent(true);
        artwork.setCycleCount(AnimationPlayer.INDEFINITE);
        artwork.setMuted(true);
        try {
            artwork.setAnimation(AnimationIO.read(SplashScreen.class.getResource(RESOURCES + "splash.afx")));
        } catch (IOException | RuntimeException e) {
            // Cosmetic artwork must never prevent the editor from opening.
            System.getLogger(SplashScreen.class.getName()).log(System.Logger.Level.WARNING,
                    "Could not load splash artwork", e);
        }

        Label edition = label("THE JAVAFX MOTION STUDIO", "splash-eyebrow");
        HBox heading = new HBox(label("Animator", "splash-title"), label("FX", "splash-title-accent"));
        heading.setAlignment(Pos.CENTER);
        VBox branding = new VBox(4, heading, label("Bring your ideas to life.", "splash-tagline"));
        branding.setAlignment(Pos.TOP_CENTER);
        branding.setPadding(new Insets(280, 0, 0, 0));
        branding.setMouseTransparent(true);

        HBox signature = new HBox(8, label("DLSC", "splash-signature"),
                label("Software & Consulting", "splash-credit"));
        signature.setAlignment(Pos.CENTER_LEFT);
        BorderPane footer = new BorderPane();
        footer.setLeft(signature);
        footer.setRight(label("v" + SystemDialogs.version(), "splash-credit"));
        VBox bottom = new VBox(10, status, label("Click anywhere or press Esc to skip", "splash-hint"), footer);
        bottom.setAlignment(Pos.CENTER);
        BorderPane chrome = new BorderPane();
        chrome.setPadding(new Insets(28, 30, 22, 30));
        chrome.setTop(edition);
        BorderPane.setAlignment(edition, Pos.CENTER);
        chrome.setBottom(bottom);
        chrome.setPickOnBounds(false);

        StackPane root = new StackPane(artwork, branding, chrome);
        root.getStyleClass().add("splash");
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(root.widthProperty());
        clip.heightProperty().bind(root.heightProperty());
        clip.setArcWidth(36);
        clip.setArcHeight(36);
        root.setClip(clip);
        Scene scene = new Scene(root, 720, 460, Color.TRANSPARENT);
        scene.getStylesheets().add(SplashScreen.class.getResource(RESOURCES + "splash.css").toExternalForm());
        scene.setOnMouseClicked(event -> skip());
        scene.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                skip();
                event.consume();
            }
        });
        stage.setScene(scene);
        stage.setOnCloseRequest(event -> {
            event.consume();
            skip();
        });
        stage.setOnHidden(event -> close());
        fade = new FadeTransition(Duration.millis(240), root);
        fade.setFromValue(1);
        fade.setToValue(0);
        fade.setOnFinished(event -> close());
        introduction.setOnFinished(event -> {
            introductionFinished = true;
            finishIfReady();
        });
    }

    /**
     * Shows the splash before constructing the editor on the JavaFX thread.
     */
    public void show(Runnable prepareEditor) {
        stage.show();
        stage.centerOnScreen();
        artwork.play();
        introduction.playFromStart();
        // Give the splash a rendering pulse before the editor builds its scene graph.
        prepareDelay.setOnFinished(event -> {
            try {
                prepareEditor.run();
            } catch (RuntimeException | Error e) {
                close();
                throw e;
            }
        });
        prepareDelay.playFromStart();
    }

    /**
     * Supplies the action that shows the fully prepared editor.
     */
    public void ready(Runnable showEditor) {
        if (closed || finishing) return;
        reveal = showEditor;
        status.setText("Your workspace is ready");
        finishIfReady();
    }

    private void skip() {
        introduction.stop();
        introductionFinished = true;
        finishIfReady();
    }

    private void finishIfReady() {
        if (closed || finishing || !introductionFinished || reveal == null) return;
        finishing = true;
        try {
            reveal.run();
            stage.toFront();
            fade.playFromStart();
        } catch (RuntimeException | Error e) {
            close();
            throw e;
        } finally {
            reveal = null;
        }
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        prepareDelay.stop();
        introduction.stop();
        fade.stop();
        reveal = null;
        artwork.stop();
        artwork.dispose();
        stage.hide();
    }

    private static Label label(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }
}
