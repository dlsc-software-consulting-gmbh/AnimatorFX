package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.Marker;
import com.dlsc.animatorfx.model.SoundCue;
import com.dlsc.animatorfx.model.StateMachine;
import com.dlsc.animatorfx.model.io.AnimationFile;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimelineDocumentEditsTest {

    private static AnimationFile fixture() {
        StateMachine machine = new StateMachine("machine", "idle",
                List.of(new StateMachine.State("idle", "walk", false, 10, 20),
                        new StateMachine.State("run", "walk", false, 30, 40)),
                List.of(new StateMachine.Transition("idle", "run", "start")));
        Animation animation = Animation.create("timeline", 320, 180, 4)
                .withFrameRate(24)
                .withMarkers(List.of(new Marker("walk", 0, 1), new Marker("jump", 1, 2)))
                .withAssets(List.of(new Asset("audio", Asset.Kind.AUDIO, "audio.wav", "Audio"),
                        new Asset("image", Asset.Kind.IMAGE, "image.png", "Image")))
                .withStateMachines(List.of(machine));
        return new AnimationFile(animation, Map.of("audio", new byte[]{1, 2}, "image", new byte[]{3, 4}));
    }

    @Test
    void markerRenamePropagatesToStatesAndReferencedMarkerCannotBeDeleted() throws Exception {
        AnimationFile input = fixture();
        var renamed = DocumentEdits.apply(input, List.of(
                new DocumentEdits.UpdateMarker("walk", "locomotion", 0.25, 1.5)));

        assertEquals("locomotion", renamed.file().animation().markers().getFirst().name());
        assertEquals("locomotion", renamed.file().animation().stateMachines().getFirst()
                .states().getFirst().marker());
        assertThrows(AutomationException.class, () -> DocumentEdits.apply(renamed.file(),
                List.of(new DocumentEdits.DeleteMarker("locomotion"))));
        assertEquals("walk", input.animation().markers().getFirst().name());
    }

    @Test
    void cueEditsPreserveCreatedIdAndRejectNonAudioAssetsAtomically() throws Exception {
        AnimationFile input = fixture();
        SoundCue cue = new SoundCue("cue-id", "impact", 1.25, "audio", 0.7, false);
        var created = DocumentEdits.apply(input, List.of(new DocumentEdits.CreateCue(cue)));
        assertEquals(cue, created.file().animation().cues().getFirst());

        var updated = DocumentEdits.apply(created.file(), List.of(
                new DocumentEdits.UpdateCue("cue-id", "quiet impact", null, 2.0, 0.4, true)));
        assertEquals(new SoundCue("cue-id", "quiet impact", 2, "audio", 0.4, true),
                updated.file().animation().cues().getFirst());
        assertThrows(AutomationException.class, () -> DocumentEdits.apply(updated.file(), List.of(
                new DocumentEdits.CreateCue(new SoundCue("bad-cue", "invalid", 1, "image", 1, false)))));
        assertEquals(1, updated.file().animation().cues().size());
    }

    @Test
    void timelineApprovalDescriptionNamesChangedCueAndReferences() throws Exception {
        SoundCue cue = new SoundCue("cue-id", "impact", 1.25, "audio", 0.7, false);
        AnimationFile input = new AnimationFile(fixture().animation().withCues(List.of(cue)), fixture().assets());

        var updated = DocumentEdits.apply(input, List.of(
                new DocumentEdits.UpdateCue("cue-id", "quiet impact", null, 2.0, 0.4, true)));

        String description = String.join("\n", updated.changes());
        assertTrue(description.contains("cue-id"), description);
        assertTrue(description.contains("impact"), description);
        assertTrue(description.contains("audio"), description);
        assertTrue(description.contains("1.25"), description);
        assertTrue(description.contains("2.0"), description);
        assertTrue(description.contains("0.7"), description);
        assertTrue(description.contains("0.4"), description);
    }

    @Test
    void machineEditsPreserveStateAndTransitionReferences() throws Exception {
        AnimationFile input = fixture();
        var updated = DocumentEdits.apply(input, List.of(
                new DocumentEdits.UpdateState("machine", "idle", "ready", null, null,
                        null, null, null, false),
                new DocumentEdits.CreateTransition("machine",
                        new StateMachine.Transition("ready", "run", "finish"))));

        StateMachine machine = updated.file().animation().stateMachines().getFirst();
        assertEquals("ready", machine.initialState());
        assertEquals("ready", machine.transitions().getFirst().source());
        assertEquals("ready", machine.transitions().getLast().source());
        assertEquals(2, machine.transitions().size());
    }

    @Test
    void invalidMachineEditDoesNotCommitEarlierBatchOperations() {
        AnimationFile input = fixture();
        assertThrows(AutomationException.class, () -> DocumentEdits.apply(input, List.of(
                new DocumentEdits.CreateMarker("temporary", 2, 3),
                new DocumentEdits.DeleteStates("machine", List.of("idle", "run")))));

        assertEquals(2, input.animation().markers().size());
        assertEquals("idle", input.animation().stateMachines().getFirst().initialState());
    }
}
