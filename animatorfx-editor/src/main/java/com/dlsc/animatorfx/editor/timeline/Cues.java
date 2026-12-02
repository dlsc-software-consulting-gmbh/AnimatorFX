package com.dlsc.animatorfx.editor.timeline;

import com.dlsc.animatorfx.automation.CueOperations;
import com.dlsc.animatorfx.editor.audio.AudioImport;
import com.dlsc.animatorfx.editor.doc.Command;
import com.dlsc.animatorfx.editor.doc.Commands;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.SoundCue;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * The sound cue edits that the cue lane, the timeline header and the marker menu share.
 */
public final class Cues {

    private Cues() {
    }

    /** A cue time: on a frame unless {@code free}, and inside the document. */
    public static double snapped(Animation animation, double time, boolean free) {
        return CueOperations.snapped(animation, time, free);
    }

    /** The audio assets of a document, in the order of its asset list. */
    public static List<Asset> audioAssets(Animation animation) {
        return CueOperations.audioAssets(animation);
    }

    /**
     * The sound a new cue gets when nothing else is said: the one used last if the document
     * still has it, else the sound of the newest cue, else of the top audio layer, else the
     * newest audio asset. Empty for a document without sounds.
     */
    public static Optional<String> defaultAsset(Animation animation, String lastUsedOrNull) {
        return CueOperations.defaultAsset(animation, lastUsedOrNull);
    }

    /** Adds a cue for an audio asset at the frame of a time, named after the sound. */
    public static Command add(String cueId, String assetId, double time) {
        return Commands.setDocument("Add Cue", a -> {
            String name = a.assets().stream().filter(asset -> asset.id().equals(assetId))
                    .map(asset -> AudioImport.baseName(asset.name())).findFirst().orElse("Cue");
            return Commands.addCue(new SoundCue(cueId, name, snapped(a, time, false), assetId, 1, false)).apply(a);
        });
    }

    /**
     * Moves cues by a time span. The first one lands on a frame unless {@code free}; the others
     * keep their distance to it; all of them stay inside the document.
     */
    public static Command move(Collection<String> cueIds, double delta, boolean free) {
        List<String> ids = List.copyOf(cueIds);
        return Commands.setDocument(ids.size() == 1 ? "Move Cue" : "Move Cues",
                a -> CueOperations.move(a, ids, delta, free));
    }
}
