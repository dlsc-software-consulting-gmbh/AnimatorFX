package com.dlsc.animatorfx.editor.ui;

import com.dlsc.gemsfx.DrawerStackPane;
import com.dlsc.gemsfx.GlassPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Drawer configured to avoid viewport-sized intermediate textures on HiDPI displays.
 */
final class StateMachineDrawer extends DrawerStackPane {

    StateMachineDrawer() {
        setId("state-machine-drawer");

        GlassPane glass = getChildren().stream().filter(GlassPane.class::isInstance)
                .map(GlassPane.class::cast).findFirst().orElseThrow();
        glass.fadeInOutProperty().unbind();
        glass.setFadeInOut(false);
        glass.setBlockingOpacity(1);
        glass.getStyleClass().add("state-machine-drawer-glass");

        VBox drawer = getChildren().stream().filter(VBox.class::isInstance)
                .map(VBox.class::cast).filter(node -> node.getStyleClass().contains("drawer"))
                .findFirst().orElseThrow();
        // GemsFX enables caching during its slide animation; caching the whole drawer can exceed GPU limits.
        drawer.cacheProperty().addListener((obs, oldValue, cached) -> {
            if (cached) drawer.setCache(false);
        });

        Region left = new Region();
        left.getStyleClass().add("drawer-corner-left");
        left.setMinWidth(12);
        left.setPrefWidth(12);
        left.setMaxWidth(12);
        Region middle = new Region();
        middle.getStyleClass().add("drawer-top-middle");
        HBox.setHgrow(middle, Priority.ALWAYS);
        Region right = new Region();
        right.getStyleClass().add("drawer-corner-right");
        right.setMinWidth(12);
        right.setPrefWidth(12);
        right.setMaxWidth(12);
        HBox top = new HBox(left, middle, right);
        top.setManaged(false);
        top.setMouseTransparent(true);
        drawer.getChildren().addFirst(top);
        Runnable resizeTop = () -> top.resizeRelocate(0, 0, drawer.getWidth(), Math.min(12, drawer.getHeight()));
        drawer.widthProperty().addListener(obs -> resizeTop.run());
        drawer.heightProperty().addListener(obs -> resizeTop.run());
    }
}
