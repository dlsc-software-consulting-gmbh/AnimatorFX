/**
 * Provides shared document editing, bounded file snapshots and frame rendering.
 *
 * <p>Used by editor commands and the standalone CLI to inspect, validate and
 * edit native animations while preserving immutable documents and asset bytes.
 * Does not depend on the editor UI or an AI provider.
 */
module com.dlsc.animatorfx.automation {
    requires transitive com.dlsc.animatorfx.model;
    requires com.dlsc.animatorfx.player;
    requires javafx.graphics;
    requires java.desktop;

    exports com.dlsc.animatorfx.automation;
}
