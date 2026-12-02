package com.dlsc.animatorfx.editor.ui;

import com.dlsc.animatorfx.model.Layers;
import com.dlsc.animatorfx.model.io.AnimationIO;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SplashArtworkTest {

    @Test
    void bundledArtworkIsEditableAndItsOrbitLoopsWithoutAJump() throws Exception {
        Path resource = Path.of("src/main/resources/com/dlsc/animatorfx/editor/splash.afx");
        if (Boolean.getBoolean("animatorfx.splash.write")) {
            AnimationIO.write(SplashArtwork.create(), resource);
        }
        assertTrue(Files.exists(resource), "The splash needs its bundled AnimatorFX artwork");
        var animation = AnimationIO.read(resource).animation();
        var satellite = Layers.find(animation, "satellite-0").orElseThrow().base().transform().position();
        assertNotEquals(satellite.at(0), satellite.at(1.5), "The splash must actually animate");
        assertTrue(Math.abs(satellite.at(0).x() - satellite.at(animation.duration()).x()) < 0.001);
        assertTrue(Math.abs(satellite.at(0).y() - satellite.at(animation.duration()).y()) < 0.001);
        ByteArrayOutputStream generated = new ByteArrayOutputStream();
        AnimationIO.write(SplashArtwork.create(), generated);
        assertArrayEquals(generated.toByteArray(), Files.readAllBytes(resource),
                "Regenerate splash.afx after changing the artwork");
    }
}
