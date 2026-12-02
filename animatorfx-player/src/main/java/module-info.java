/**
 * Provides JavaFX playback, evaluation and rendering of AnimatorFX animations.
 *
 * <p>Used to embed animations in applications, preview them in the editor and
 * render frames through automation. Supports application-bound slots,
 * state-machine playback, audio/video layers and sound cues.
 */
// Qualified-export targets are not on the module path when this module compiles.
@SuppressWarnings("module")
module com.dlsc.animatorfx.player {
    requires transitive com.dlsc.animatorfx.model;
    requires transitive javafx.graphics;
    requires transitive javafx.controls;
    requires javafx.media;

    exports com.dlsc.animatorfx.player;
    // The renderer remains internal to the editor and automation module.
    exports com.dlsc.animatorfx.player.render to com.dlsc.animatorfx.editor, com.dlsc.animatorfx.automation;
    // the audio output is no API either: the editor replaces it in its tests and observes scrubbing
    exports com.dlsc.animatorfx.player.internal.audio to com.dlsc.animatorfx.editor;
    exports com.dlsc.animatorfx.player.internal.video to com.dlsc.animatorfx.editor;
}
