package com.dlsc.animatorfx.editor.ui;

import javafx.beans.InvalidationListener;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** A guided introduction to the controls already present in the editor window. */
final class IntroductionOverlay extends Pane {

    record Step(String title, String description, Supplier<Node> target) {
    }

    private final List<Step> steps;
    private final Runnable onDismiss;
    private final BooleanSupplier dialogShowing;
    private final Region top = veil();
    private final Region bottom = veil();
    private final Region left = veil();
    private final Region right = veil();
    private final Region highlight = new Region();
    private final Label title = new Label();
    private final Label description = new Label();
    private final Label progress = new Label();
    private final Button back = new Button("Back");
    private final Button next = new Button("Next");
    private final Button skip = new Button("Skip");
    private final VBox card;
    private int index;
    private Node focusBefore;

    IntroductionOverlay(List<Step> steps, Runnable onDismiss, BooleanSupplier dialogShowing) {
        this.steps = List.copyOf(steps);
        this.onDismiss = onDismiss;
        this.dialogShowing = dialogShowing;
        setId("introduction");
        setVisible(false);
        setPickOnBounds(true);
        highlight.setManaged(false);
        highlight.getStyleClass().add("introduction-highlight");
        highlight.setMouseTransparent(true);
        title.getStyleClass().add("introduction-title");
        description.getStyleClass().add("introduction-description");
        description.setWrapText(true);
        progress.setId("introduction-progress");
        progress.getStyleClass().add("introduction-progress");
        next.setId("introduction-next");
        back.setId("introduction-back");
        skip.setId("introduction-skip");
        next.getStyleClass().add("accent");
        back.setOnAction(e -> showStep(index - 1));
        next.setOnAction(e -> {
            if (index + 1 == this.steps.size()) dismiss();
            else showStep(index + 1);
        });
        skip.setOnAction(e -> dismiss());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox actions = new HBox(8, skip, spacer, back, next);
        actions.setAlignment(Pos.CENTER_LEFT);
        card = new VBox(10, progress, title, description, actions);
        card.setPadding(new Insets(16));
        card.getStyleClass().add("introduction-card");
        card.setManaged(false);
        getChildren().addAll(top, bottom, left, right, highlight, card);
        for (Step step : this.steps) {
            Node target = step.target().get();
            if (target != null) {
                InvalidationListener relayout = obs -> requestLayout();
                target.boundsInLocalProperty().addListener(relayout);
                target.localToSceneTransformProperty().addListener(relayout);
                target.visibleProperty().addListener(relayout);
            }
        }
        sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null) oldScene.removeEventFilter(KeyEvent.KEY_PRESSED, keyFilter);
            if (newScene != null) newScene.addEventFilter(KeyEvent.KEY_PRESSED, keyFilter);
        });
    }

    private final EventHandler<KeyEvent> keyFilter = this::handleKey;

    private void handleKey(KeyEvent event) {
        if (!isVisible() || dialogShowing.getAsBoolean()) return;
        if (event.getCode() == KeyCode.ESCAPE) {
            dismiss();
            event.consume();
        } else if (event.getCode() == KeyCode.TAB) {
            List<Button> buttons = index == 0 ? List.of(skip, next) : List.of(skip, back, next);
            int position = buttons.indexOf(getScene().getFocusOwner());
            int increment = event.isShiftDown() ? -1 : 1;
            buttons.get(position < 0 ? 0 : Math.floorMod(position + increment, buttons.size())).requestFocus();
            event.consume();
        } else if (!(event.getTarget() instanceof Node node) || !isDescendant(node)) {
            event.consume();
        }
    }

    private boolean isDescendant(Node node) {
        for (Node current = node; current != null; current = current.getParent()) {
            if (current == this) return true;
        }
        return false;
    }

    void start() {
        if (getScene() != null && !isVisible()) focusBefore = getScene().getFocusOwner();
        setVisible(true);
        showStep(0);
        next.requestFocus();
    }

    private void dismiss() {
        setVisible(false);
        onDismiss.run();
        if (focusBefore != null && focusBefore.getScene() == getScene()) focusBefore.requestFocus();
    }

    private void showStep(int step) {
        index = step;
        Step current = steps.get(index);
        title.setText(current.title());
        description.setText(current.description());
        progress.setText((index + 1) + " of " + steps.size());
        back.setDisable(index == 0);
        next.setText(index + 1 == steps.size() ? "Finish" : "Next");
        requestLayout();
    }

    private static Region veil() {
        Region region = new Region();
        region.setManaged(false);
        region.getStyleClass().add("introduction-veil");
        return region;
    }

    @Override
    protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        Node target = steps.get(index).target().get();
        Bounds bounds = null;
        if (target != null && target.getScene() == getScene()) {
            boolean visible = true;
            for (Node node = target; node != null; node = node.getParent()) {
                visible &= node.isVisible();
            }
            if (visible) bounds = sceneToLocal(target.localToScene(target.getBoundsInLocal()));
        }
        double x = bounds == null ? 0 : Math.max(0, Math.min(width, bounds.getMinX() - 3));
        double y = bounds == null ? 0 : Math.max(0, Math.min(height, bounds.getMinY() - 3));
        double endX = bounds == null ? 0 : Math.max(x, Math.min(width, bounds.getMaxX() + 3));
        double endY = bounds == null ? 0 : Math.max(y, Math.min(height, bounds.getMaxY() + 3));
        boolean hasTarget = endX > x && endY > y;
        top.resizeRelocate(0, 0, width, hasTarget ? y : height);
        bottom.resizeRelocate(0, endY, width, hasTarget ? height - endY : 0);
        left.resizeRelocate(0, y, hasTarget ? x : 0, endY - y);
        right.resizeRelocate(endX, y, hasTarget ? width - endX : 0, endY - y);
        highlight.setVisible(hasTarget);
        highlight.resizeRelocate(x, y, endX - x, endY - y);

        double cardWidth = Math.min(320, Math.max(0, width - 32));
        double cardHeight = card.prefHeight(cardWidth);
        double cardX = hasTarget ? (endX + 16 + cardWidth <= width ? endX + 16 : x - cardWidth - 16)
                : (width - cardWidth) / 2;
        if (cardX < 16) cardX = (width - cardWidth) / 2;
        double cardY = hasTarget ? y : (height - cardHeight) / 2;
        cardX = Math.max(0, Math.min(width - cardWidth, cardX));
        cardY = Math.max(0, Math.min(height - cardHeight, cardY));
        card.resizeRelocate(cardX, cardY, cardWidth, cardHeight);
    }
}
