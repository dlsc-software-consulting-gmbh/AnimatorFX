/**
 * Converts SVG, Lottie and FXML content into AnimatorFX documents and exports
 * animations to Lottie.
 *
 * <p>Provides format conversion for editor import/export workflows and
 * standalone tools, including bounded and confined import APIs for untrusted
 * content.
 */
module com.dlsc.animatorfx.importer {
    requires transitive com.dlsc.animatorfx.model;
    requires java.xml;
    requires com.lottie4j.core;
    requires javafx.fxml;
    requires javafx.graphics;
    requires javafx.controls;

    exports com.dlsc.animatorfx.importer;
}
