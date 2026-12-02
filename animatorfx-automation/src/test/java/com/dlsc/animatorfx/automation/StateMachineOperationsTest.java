package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Marker;
import com.dlsc.animatorfx.model.StateMachine;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StateMachineOperationsTest {

    @Test
    void renamingAStatePreservesItsIdentityAcrossTransitions() {
        StateMachine machine = new StateMachine("machine", "idle",
                List.of(new StateMachine.State("idle", "marker", false, 1, 2),
                        new StateMachine.State("busy", "marker", false, 3, 4)),
                List.of(new StateMachine.Transition("idle", "busy", "go"),
                        new StateMachine.Transition("busy", "idle", null)));
        Animation animation = Animation.create("doc", 100, 100, 1)
                .withMarkers(List.of(new Marker("marker", 0, 1)))
                .withStateMachines(List.of(machine));

        Animation changed = StateMachineOperations.updateState(animation, "machine", "idle",
                "ready", null, null, null, null, null, false);

        StateMachine result = changed.stateMachines().getFirst();
        assertEquals("ready", result.initialState());
        assertEquals("ready", result.transitions().getFirst().source());
        assertEquals("ready", result.transitions().get(1).target());
    }

    @Test
    void refusesDeletingTheLastStateAndInvalidCompletionTransitions() {
        StateMachine machine = new StateMachine("machine", "idle",
                List.of(new StateMachine.State("idle", "marker", true, 0, 0)), List.of());
        Animation animation = Animation.create("doc", 100, 100, 1)
                .withMarkers(List.of(new Marker("marker", 0, 1)))
                .withStateMachines(List.of(machine));

        assertThrows(IllegalArgumentException.class,
                () -> StateMachineOperations.deleteStates(animation, "machine", List.of("idle")));
        assertThrows(IllegalArgumentException.class,
                () -> StateMachineOperations.createTransition(animation, "machine",
                        new StateMachine.Transition("idle", "idle", null)));
    }
}
