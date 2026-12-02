/**
 * Demonstrates embedding AnimatorFX animations in JavaFX applications.
 *
 * <p>Provides bundled animations, interactive examples and a sample launcher
 * that runs independently or from the editor. Uses the playback runtime
 * without depending on the editor.
 */
module com.dlsc.animatorfx.samples {
    requires com.dlsc.animatorfx.player;

    exports com.dlsc.animatorfx.samples;
}
