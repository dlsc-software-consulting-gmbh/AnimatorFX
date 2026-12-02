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
 * A smart home dashboard with four state machines: light, thermostat, lock and a mode that
 * coordinates the other three.
 */
final class SmartHomeDemo extends BorderPane {

    private final MachineStack stack = new MachineStack(Samples.load(Samples.SMART_HOME));

    SmartHomeDemo() {
        stack.setId("smart-home-stack");
        StateMachineController mode = stack.getController("mode");
        mode.stateProperty().addListener((observable, old, state) -> applyMode(state));
        stack.getView("light").getElement("light").setOnMouseClicked(event -> stack.request("light", "toggle"));
        stack.getView("thermostat").getElement("thermostat")
                .setOnMouseClicked(event -> stack.request("thermostat", "next"));
        stack.getView("lock").getElement("lock").setOnMouseClicked(event -> stack.request("lock", "toggle"));
        for (String name : new String[] {"home", "away", "night"}) {
            stack.getView("mode").getElement("mode-" + name).setOnMouseClicked(event -> mode.send(name));
        }

        HBox states = new HBox(24, Demos.state(stack, "light", "Light"), Demos.state(stack, "thermostat", "Thermostat"),
                Demos.state(stack, "lock", "Lock"), Demos.state(stack, "mode", "Mode"));
        states.setAlignment(Pos.CENTER);
        Button intrude = new Button("Simulate Intrusion");
        intrude.setId("lock-intrude");
        intrude.disableProperty().bind(Bindings.notEqual("locked", stack.getController("lock").stateProperty()));
        intrude.setOnAction(event -> stack.request("lock", "intrude"));
        HBox buttons = new HBox(10, Demos.modeButton(mode, "home", "Home"), Demos.modeButton(mode, "away", "Away"),
                Demos.modeButton(mode, "night", "Night"), intrude);
        buttons.setAlignment(Pos.CENTER);
        Label instructions = new Label("Click the light, the thermostat or the lock, or switch the mode: "
                + "away and night lock the door and change the light and the heating.");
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

    private void applyMode(String mode) {
        switch (mode) {
            case "home" -> {
                stack.request("light", "on");
                stack.request("thermostat", "idle");
                stack.request("lock", "unlock");
            }
            case "away" -> {
                stack.request("light", "off");
                stack.request("thermostat", "eco");
                stack.request("lock", "lock");
            }
            case "night" -> {
                stack.request("light", "dim");
                stack.request("thermostat", "heat");
                stack.request("lock", "lock");
            }
            case null, default -> { }
        }
    }

    AnimationPlayer getPlayer() {
        return stack.getPlayer();
    }

    void dispose() {
        stack.dispose();
    }
}
