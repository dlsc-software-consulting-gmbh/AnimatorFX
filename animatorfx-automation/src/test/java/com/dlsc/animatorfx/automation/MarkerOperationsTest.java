package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Marker;
import com.dlsc.animatorfx.model.StateMachine;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MarkerOperationsTest {

    @Test
    void updatesMarkerReferencesAndLimitsItsRange() {
        StateMachine machine = new StateMachine("machine", "idle",
                List.of(new StateMachine.State("idle", "intro", false, 1, 2)), List.of());
        Animation animation = Animation.create("doc", 100, 100, 1)
                .withMarkers(List.of(new Marker("intro", 0, 0.5)))
                .withStateMachines(List.of(machine));

        Animation updated = MarkerOperations.update(animation, "intro", "opening", -2.0, 3.0);

        assertEquals(new Marker("opening", 0, 1), updated.markers().getFirst());
        assertEquals("opening", updated.stateMachines().getFirst().states().getFirst().marker());
    }

    @Test
    void refusesDuplicateNamesAndDeletingAReferencedMarker() {
        StateMachine machine = new StateMachine("machine", "idle",
                List.of(new StateMachine.State("idle", "intro", false, 0, 0)), List.of());
        Animation animation = Animation.create("doc", 100, 100, 1)
                .withMarkers(List.of(new Marker("intro", 0, 0.5), new Marker("outro", 0.5, 1)))
                .withStateMachines(List.of(machine));

        assertThrows(IllegalArgumentException.class,
                () -> MarkerOperations.update(animation, "intro", "outro", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> MarkerOperations.delete(animation, "intro"));
    }
}
