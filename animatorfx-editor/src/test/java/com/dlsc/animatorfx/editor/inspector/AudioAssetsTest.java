package com.dlsc.animatorfx.editor.inspector;

import com.dlsc.animatorfx.editor.audio.TestSounds;
import com.dlsc.animatorfx.editor.audio.RecordingAudioOutput;
import com.dlsc.animatorfx.editor.audio.SoundPreview;
import com.dlsc.animatorfx.editor.doc.Commands;
import com.dlsc.animatorfx.editor.ui.EditorUiTest;
import com.dlsc.animatorfx.model.Asset;
import com.dlsc.animatorfx.model.AudioLayer;
import com.dlsc.animatorfx.model.SoundCue;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2MZ;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.util.concurrent.TimeUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Audio assets in the Assets tab. */
class AudioAssetsTest extends EditorUiTest {

    private AssetsView assets;

    @BeforeEach
    void content() {
        assets = window.getSidePanel().getAssets();
        run(() -> doc.addAsset(new Asset("snd", Asset.Kind.AUDIO, "assets/snd.wav", "chime.wav"), TestSounds.chimes(0.5)));
        layout();
    }

    private Node row() {
        return fx(() -> assets.lookup(".asset-row"));
    }

    private String detail() {
        return fx(() -> ((Label) row().lookup(".asset-detail")).getText());
    }

    private static AudioLayer audio(String id) {
        AudioLayer layer = AudioLayer.create(id, "snd", 0, 1);
        return layer.withBase(layer.base().withId(id));
    }

    @Test
    void thePreviewButtonPlaysTheAssetAndStopsOnTheSecondClick() {
        List<RecordingAudioOutput> outputs = RecordingAudioOutput.install();
        try {
            ButtonBase preview = fx(() -> (ButtonBase) row().lookup(".asset-preview"));
            assertNotNull(preview);
            run(preview::fire);
            assertEquals(1, outputs.size());
            RecordingAudioOutput output = outputs.getFirst();
            assertEquals("snd", output.snippets.getFirst().getFirst().assetId());
            assertEquals(0, output.snippets.getFirst().getFirst().mediaTime(), 1e-9);
            run(preview::fire);
            assertTrue(output.disposed);
        } finally {
            run(() -> SoundPreview.shared().stop());
            RecordingAudioOutput.uninstall();
        }
    }

    @Test
    void rebuildingRowsKeepsThePlayingIndicatorAndRemovingTheAssetStopsPlayback() {
        List<RecordingAudioOutput> outputs = RecordingAudioOutput.install();
        try {
            run(() -> {
                ((ButtonBase) row().lookup(".asset-preview")).fire();
                doc.addAsset(new Asset("other", Asset.Kind.AUDIO, "assets/other.wav", "other.wav"),
                        TestSounds.chimes(0.5));
                Node playing = assets.lookupAll(".asset-row").stream()
                        .filter(node -> "snd".equals(node.getUserData())).findFirst().orElseThrow();
                FontIcon icon = (FontIcon) ((ButtonBase) playing.lookup(".asset-preview")).getGraphic();
                assertEquals(Material2MZ.STOP, icon.getIconCode());
                assets.remove("snd");
                assertTrue(outputs.getFirst().disposed);
                assertNull(SoundPreview.shared().getOwner());
            });
        } finally {
            run(() -> SoundPreview.shared().stop());
            RecordingAudioOutput.uninstall();
        }
    }

    @Test
    void playingAnotherAssetStopsTheFirstPreview() {
        List<RecordingAudioOutput> outputs = RecordingAudioOutput.install();
        try {
            run(() -> {
                doc.addAsset(new Asset("other", Asset.Kind.AUDIO, "assets/other.wav", "other.wav"),
                        TestSounds.chimes(0.5));
                Node first = assets.lookupAll(".asset-row").stream()
                        .filter(node -> "snd".equals(node.getUserData())).findFirst().orElseThrow();
                Node second = assets.lookupAll(".asset-row").stream()
                        .filter(node -> "other".equals(node.getUserData())).findFirst().orElseThrow();
                ((ButtonBase) first.lookup(".asset-preview")).fire();
                ((ButtonBase) second.lookup(".asset-preview")).fire();
                assertTrue(outputs.getFirst().disposed);
                assertEquals("other", outputs.getLast().snippets.getFirst().getFirst().assetId());
                assertEquals(Material2MZ.PLAY_ARROW,
                        ((FontIcon) ((ButtonBase) first.lookup(".asset-preview")).getGraphic()).getIconCode());
                assertEquals(Material2MZ.STOP,
                        ((FontIcon) ((ButtonBase) second.lookup(".asset-preview")).getGraphic()).getIconCode());
            });
        } finally {
            run(() -> SoundPreview.shared().stop());
            RecordingAudioOutput.uninstall();
        }
    }

    @Test
    void unavailableAudioPreviewReportsAnError() {
        ButtonBase preview = fx(() -> (ButtonBase) row().lookup(".asset-preview"));
        assertNotNull(preview);
        run(preview::fire);
        assertNotNull(fx(assets::getMessage));
    }

    @Test
    void arrivingWaveformUpdatesTheExistingAudioRow() throws Exception {
        Node original = fx(() -> {
            doc.addAsset(new Asset("new", Asset.Kind.AUDIO, "assets/new.wav", "new.wav"), TestSounds.chimes(0.25));
            return assets.lookupAll(".asset-row").stream()
                    .filter(node -> "new".equals(node.getUserData())).findFirst().orElseThrow();
        });
        Node preview = fx(() -> original.lookup(".asset-preview"));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS,
                () -> fx(() -> assets.lookupAll(".asset-row").stream()
                        .filter(node -> "new".equals(node.getUserData()))
                        .anyMatch(node -> node.lookup(".asset-waveform") != null)));

        assertNotNull(fx(() -> original.lookup(".asset-waveform")),
                "The waveform must appear without replacing its row");
        assertEquals(preview, fx(() -> original.lookup(".asset-preview")));
        assertNull(fx(() -> original.lookup(".asset-sound-icon")));
    }

    @Test
    void anAudioAssetShowsItsKindSizeLengthAndWaveform() throws Exception {
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> fx(() -> row().lookup(".asset-waveform") != null));
        layout();

        assertEquals("Audio · 0.500 s\n21.6 KB · unused", detail());
        assertNotNull(row().lookup(".asset-waveform"));
        assertNull(row().lookup(".asset-sound-icon"), "the waveform replaced the speaker");
    }

    @Test
    void theUsageCountsLayersAndCues() {
        add(audio("a"));
        execute(Commands.addCue(new SoundCue("c1", "one", 0.5, "snd", 1, false)));
        execute(Commands.addCue(new SoundCue("c2", "two", 1.5, "snd", 1, false)));
        layout();

        assertTrue(detail().endsWith("used 3×"), detail());
    }

    @Test
    void removingASoundInUseIsRefusedAndSaysWhatUsesIt() {
        add(audio("a"));
        execute(Commands.addCue(new SoundCue("c1", "one", 0.5, "snd", 1, false)));
        execute(Commands.addCue(new SoundCue("c2", "two", 1.5, "snd", 1, false)));

        run(() -> assets.remove("snd"));
        assertEquals("“chime.wav” is used by 1 layer and 2 cues. Delete or reassign them first.", assets.getMessage());
        assertEquals(1, doc.getAnimation().assets().size());

        execute(Commands.removeCues(java.util.List.of("c1", "c2")));
        run(() -> assets.remove("snd"));
        assertEquals("“chime.wav” is used by 1 layer. Delete or reassign it first.", assets.getMessage());

        execute(Commands.removeLayers(java.util.List.of("a")));
        execute(Commands.addCue(new SoundCue("c3", "three", 0.5, "snd", 1, false)));
        run(() -> assets.remove("snd"));
        assertEquals("“chime.wav” is used by 1 cue. Delete or reassign it first.", assets.getMessage());

        execute(Commands.removeCues(java.util.List.of("c3")));
        run(() -> assets.remove("snd"));
        assertTrue(doc.getAnimation().assets().isEmpty());
    }

    @Test
    void thePlaceButtonPutsTheSoundOnTheTimelineAtThePlayhead() throws Exception {
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> fx(() -> row().lookup(".asset-waveform") != null));
        playhead(1.0);

        run(() -> ((ButtonBase) row().lookup(".asset-place")).fire());

        AudioLayer layer = (AudioLayer) doc.getAnimation().layers().get(0);
        assertEquals("chime", layer.name());
        assertEquals(1.0, layer.base().inPoint(), 1e-9);
        assertEquals(1.5, layer.base().outPoint(), 1e-9);
    }
}
