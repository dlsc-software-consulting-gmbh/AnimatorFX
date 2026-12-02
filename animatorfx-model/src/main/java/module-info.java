/**
 * Defines the immutable animation model and native {@code .afx} file format.
 *
 * <p>Provides documents, layers, animated values, interpolation and file I/O
 * shared by the editor, importers, automation and playback runtime, without
 * depending on JavaFX.
 */
module com.dlsc.animatorfx.model {
    exports com.dlsc.animatorfx.model;
    exports com.dlsc.animatorfx.model.io;
}
