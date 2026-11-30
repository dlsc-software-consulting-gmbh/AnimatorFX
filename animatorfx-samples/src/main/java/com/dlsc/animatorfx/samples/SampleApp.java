package com.dlsc.animatorfx.samples;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * Plays the sample animations with nothing but {@code animatorfx-player} and JavaFX.
 */
public final class SampleApp extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    /** System property: {@code true} starts the application with its sound switched off. */
    public static final String MUTED_PROPERTY = "animatorfx.sample.muted";

    @Override
    public void start(Stage stage) {
        show(stage, true);
    }

    /**
     * Configures and shows the samples launcher on the JavaFX application thread.
     *
     * @param stage the unshown stage used for the launcher
     * @return the launcher content, for example to set its {@link SampleBrowser#onOpenInEditorProperty() editor handler}
     */
    public static SampleBrowser show(Stage stage) {
        return show(stage, false);
    }

    private static SampleBrowser show(Stage stage, boolean standalone) {
        SampleBrowser browser = new SampleBrowser(Boolean.getBoolean(MUTED_PROPERTY));
        HeaderBar header = extend(stage, "AnimatorFX Samples");
        var heading = browser.getTop();
        browser.setTop(null);
        browser.setTop(new VBox(header, heading));
        stage.setScene(new Scene(browser, 720, 680));
        if (standalone) {
            // embedded launchers get these colours from the host's AtlantaFX theme
            stage.getScene().getStylesheets().add(SampleApp.class.getResource("standalone.css").toExternalForm());
        }
        // the views are not used again once the window is gone: give their sound back
        stage.setOnHidden(event -> browser.dispose());
        stage.show();
        return browser;
    }

    /**
     * Gives an unshown sample stage the extended style and returns the header bar that the caller places at the top
     * of the scene.
     */
    static HeaderBar extend(Stage stage, String title) {
        stage.initStyle(StageStyle.EXTENDED);
        stage.setTitle(title);
        HeaderBar header = new HeaderBar();
        header.getStyleClass().add("sample-header");
        Label label = new Label(title);
        HeaderBar.setDragType(label, HeaderDragType.DRAGGABLE_SUBTREE);
        header.setCenter(label);
        HeaderBar.systemButtonHeightProperty(stage).bind(header.heightProperty());
        return header;
    }
}
