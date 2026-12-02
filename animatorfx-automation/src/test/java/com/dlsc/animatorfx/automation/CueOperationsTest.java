package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.SoundCue;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CueOperationsTest {

    @Test
    void createsAndUpdatesCuesAgainstAudioAssetsAndDocumentBounds() {
        Asset sound = new Asset("sound", Asset.Kind.AUDIO, "sound.wav", "Sound");
        Animation animation = Animation.create("doc", 100, 100, 1)
                .withAssets(List.of(sound));

        Animation created = CueOperations.create(animation,
                new SoundCue("cue", "Cue", 2, "sound", 1.5, false));
        SoundCue cue = created.cues().getFirst();
        assertEquals(1, cue.time());
        assertEquals(1, cue.volume());

        Animation updated = CueOperations.update(created, "cue", current -> current.withMuted(true).withTime(0.25));
        assertEquals(0.25, updated.cues().getFirst().time());
        assertTrue(updated.cues().getFirst().muted());

        assertThrows(IllegalArgumentException.class, () -> CueOperations.create(animation,
                new SoundCue("bad", "Bad", 0, "missing", 1, false)));
    }

    @Test
    void deletesOnlyRequestedCueIds() {
        Asset sound = new Asset("sound", Asset.Kind.AUDIO, "sound.wav", "Sound");
        Animation animation = Animation.create("doc", 100, 100, 1).withAssets(List.of(sound))
                .withCues(List.of(new SoundCue("one", "One", 0.2, "sound", 1, false),
                        new SoundCue("two", "Two", 0.8, "sound", 0.5, true)));

        assertEquals(List.of("two"), CueOperations.delete(animation, List.of("one")).cues().stream()
                .map(SoundCue::id).toList());
    }
}
