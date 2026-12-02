package com.dlsc.animatorfx.samples;

import com.dlsc.animatorfx.player.StateMachineController;
import javafx.beans.binding.Bindings;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Controls shared by the demos that run several state machines.
 */
final class Demos {

    private Demos() {
    }

    /** A caption and the capitalised current state of a machine, with the id {@code <machine>-state}. */
    static VBox state(MachineStack stack, String machine, String caption) {
        Label title = new Label(caption);
        title.getStyleClass().add("launcher-subtitle");
        Label state = new Label();
        state.setId(machine + "-state");
        state.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        StateMachineController controller = stack.getController(machine);
        state.textProperty().bind(Bindings.createStringBinding(() -> capitalise(controller.getState()),
                controller.stateProperty()));
        VBox box = new VBox(2, title, state);
        box.setMinWidth(90);
        return box;
    }

    /** A button that sends {@code event} and is disabled while the machine is in the state of that name. */
    static Button modeButton(StateMachineController controller, String event, String text) {
        Button button = new Button(text);
        button.setId("mode-" + event);
        button.disableProperty().bind(Bindings.equal(event, controller.stateProperty()));
        button.setOnAction(action -> controller.send(event));
        return button;
    }

    private static String capitalise(String state) {
        if (state == null || state.isEmpty()) {
            return "";
        }
        return Character.toUpperCase(state.charAt(0)) + state.substring(1).replace('-', ' ');
    }
}
