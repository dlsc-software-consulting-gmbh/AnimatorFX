package com.dlsc.animatorfx.samples;

import com.dlsc.animatorfx.model.StateMachine;
import com.dlsc.animatorfx.model.io.AnimationFile;
import com.dlsc.animatorfx.player.AnimationPlayer;
import com.dlsc.animatorfx.player.AnimationView;
import com.dlsc.animatorfx.player.Fit;
import com.dlsc.animatorfx.player.StateMachineController;
import javafx.application.Platform;
import javafx.scene.layout.StackPane;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Runs every state machine of one animation at the same time. A player follows one machine,
 * so each machine gets its own view, stacked on top of each other. Every machine owns the
 * top-level group exported under its name; a view hides the groups of the other machines,
 * and only the bottom view shows the group exported as {@code background}.
 */
final class MachineStack extends StackPane {

    private final Map<String, StateMachine> machines = new LinkedHashMap<>();
    private final Map<String, AnimationView> views = new LinkedHashMap<>();
    private final Map<String, StateMachineController> controllers = new LinkedHashMap<>();
    private final Map<String, String> pending = new HashMap<>();

    MachineStack(AnimationFile file) {
        AnimationPlayer bottom = null;
        for (StateMachine machine : file.animation().stateMachines()) {
            String name = machine.name();
            AnimationView view = new AnimationView(file);
            view.setId(name + "-view");
            view.setFit(Fit.CONTAIN);
            for (StateMachine other : file.animation().stateMachines()) {
                if (other != machine) {
                    view.getElement(other.name()).setVisible(false);
                }
            }
            if (bottom == null) {
                bottom = view.getPlayer();
            } else {
                view.getElement("background").setVisible(false);
                // clicks outside of this view's widget reach the views below
                view.setPickOnBounds(false);
                view.getPlayer().mutedProperty().bind(bottom.mutedProperty());
                view.getPlayer().volumeProperty().bind(bottom.volumeProperty());
            }
            StateMachineController controller = new StateMachineController(view.getPlayer(), machine);
            controller.stateProperty().addListener((observable, old, state) -> Platform.runLater(() -> retry(name)));
            machines.put(name, machine);
            views.put(name, view);
            controllers.put(name, controller);
            getChildren().add(view);
        }
    }

    /** Starts every machine in its initial state. */
    void start() {
        controllers.values().forEach(StateMachineController::start);
    }

    AnimationView getView(String machine) {
        return views.get(machine);
    }

    StateMachineController getController(String machine) {
        return controllers.get(machine);
    }

    /** The player of the bottom view; the others follow its sound settings. */
    AnimationPlayer getPlayer() {
        return views.values().iterator().next().getPlayer();
    }

    /**
     * Sends an event to a machine. While the machine is in a transition that does not accept it,
     * the event waits for the next state; a resting (looping) state that does not accept it drops it.
     */
    void request(String machine, String event) {
        pending.remove(machine);
        if (!controllers.get(machine).send(event) && !resting(machine)) {
            pending.put(machine, event);
        }
    }

    private void retry(String machine) {
        String event = pending.remove(machine);
        if (event != null) {
            request(machine, event);
        }
    }

    private boolean resting(String machine) {
        String state = controllers.get(machine).getState();
        return machines.get(machine).states().stream()
                .anyMatch(candidate -> candidate.name().equals(state) && candidate.loop());
    }

    void dispose() {
        pending.clear();
        controllers.values().forEach(StateMachineController::stop);
        views.values().forEach(AnimationView::dispose);
    }
}
