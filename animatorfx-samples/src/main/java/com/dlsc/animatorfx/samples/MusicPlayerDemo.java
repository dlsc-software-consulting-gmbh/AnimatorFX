package com.dlsc.animatorfx.samples;

import com.dlsc.animatorfx.player.AnimationPlayer;
import com.dlsc.animatorfx.player.StateMachineController;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * A music player with three state machines: playback, which starts and stops the vinyl,
 * and an independent like button.
 */
final class MusicPlayerDemo extends BorderPane {

    private final MachineStack stack = new MachineStack(Samples.load(Samples.MUSIC_PLAYER));

    MusicPlayerDemo() {
        stack.setId("music-player-stack");
        StateMachineController playback = stack.getController("playback");
        playback.stateProperty().addListener((observable, old, state) -> {
            switch (state) {
                case "starting" -> stack.request("vinyl", "start");
                case "stopping" -> stack.request("vinyl", "stop");
                case null, default -> { }
            }
        });
        stack.getView("playback").getElement("playback")
                .setOnMouseClicked(event -> stack.request("playback", "toggle"));
        stack.getView("like").getElement("like").setOnMouseClicked(event -> stack.request("like", "toggle"));

        HBox states = new HBox(24, Demos.state(stack, "playback", "Playback"), Demos.state(stack, "vinyl", "Vinyl"),
                Demos.state(stack, "like", "Like"));
        states.setAlignment(Pos.CENTER);
        Button play = new Button();
        play.setId("music-play");
        play.textProperty().bind(Bindings.createStringBinding(() -> switch (playback.getState()) {
            case "playing", "starting" -> "Pause";
            case null, default -> "Play";
        }, playback.stateProperty()));
        play.setOnAction(event -> stack.request("playback", "toggle"));
        Button like = new Button();
        like.setId("music-like");
        StateMachineController liked = stack.getController("like");
        like.textProperty().bind(Bindings.createStringBinding(() -> switch (liked.getState()) {
            case "liked", "burst" -> "Unlike";
            case null, default -> "Like";
        }, liked.stateProperty()));
        like.setOnAction(event -> stack.request("like", "toggle"));
        HBox buttons = new HBox(10, play, like);
        buttons.setAlignment(Pos.CENTER);
        Label instructions = new Label("Click the play button or the heart. Playback spins the vinyl up and down; "
                + "the like button has a machine of its own.");
        instructions.setWrapText(true);
        VBox controls = new VBox(8, states, instructions, buttons);
        controls.setAlignment(Pos.CENTER);
        controls.setPadding(new Insets(12));
        StackPane stage = new StackPane(stack);
        stage.getStyleClass().add("sample-stage");
        stage.setPadding(new Insets(20));
        setCenter(stage);
        setBottom(controls);
        stack.start();
    }

    AnimationPlayer getPlayer() {
        return stack.getPlayer();
    }

    void dispose() {
        stack.dispose();
    }
}
