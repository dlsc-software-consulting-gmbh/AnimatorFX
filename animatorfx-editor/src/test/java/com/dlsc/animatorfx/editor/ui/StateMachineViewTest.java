package com.dlsc.animatorfx.editor.ui;

import com.dlsc.animatorfx.editor.doc.Commands;
import com.dlsc.animatorfx.editor.doc.EditorDocument;
import com.dlsc.animatorfx.model.Marker;
import com.dlsc.animatorfx.model.StateMachine;
import com.dlsc.animatorfx.model.io.AnimationIO;
import com.dlsc.animatorfx.player.AnimationPlayer;
import com.dlsc.animatorfx.player.StateMachineController;
import com.dlsc.gemsfx.DrawerStackPane;
import com.dlsc.gemsfx.GlassPane;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.CubicCurve;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.QuadCurve;
import javafx.scene.text.Text;
import javafx.scene.input.KeyCode;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StateMachineViewTest extends EditorUiTest {

    @Test
    void drawerHeaderBackgroundHasNoHorizontalSeam() {
        open();
        for (Theme.Mode mode : List.of(Theme.Mode.DARK, Theme.Mode.LIGHT)) {
            run(() -> window.getTheme().setMode(mode));
            layout();
            var image = fx(() -> window.getScene().lookup("#state-machine-drawer .drawer").snapshot(null, null));
            int x = (int) image.getWidth() / 4;
            Color above = image.getPixelReader().getColor(x, 11);
            Color seam = image.getPixelReader().getColor(x, 12);
            assertEquals(above.getRed(), seam.getRed(), 0.02, mode + " header seam");
            assertEquals(above.getGreen(), seam.getGreen(), 0.02, mode + " header seam");
            assertEquals(above.getBlue(), seam.getBlue(), 0.02, mode + " header seam");
        }
    }

    @Test
    void drawerLeavesSideMarginsAndEditorFillsPaddedInterior() {
        DrawerStackPane drawer = fx(() -> (DrawerStackPane) window.getScene().lookup("#state-machine-drawer"));
        open();
        run(() -> {
            StateMachineView editor = (StateMachineView) drawer.getDrawerContent();
            VBox container = (VBox) editor.getParent();
            Node header = container.lookup(".top");
            assertEquals(drawer.getWidth() - 200, container.getWidth(), 1);
            assertEquals(100, container.getLayoutX(), 1);
            assertTrue(container.getInsets().getLeft() > 0);
            assertTrue(container.getInsets().getRight() > 0);
            assertEquals(container.getWidth() - container.getInsets().getLeft() - container.getInsets().getRight(),
                    editor.getWidth(), 1);
            assertEquals(container.getHeight() - header.getBoundsInParent().getHeight(), editor.getHeight(), 1);
            assertTrue(header.getBoundsInParent().getHeight() <= 32, "drawer header should be compact");
            assertTrue(header.lookup(".title-label").isVisible());
            assertNull(window.getScene().lookup("#sm-close"));
        });
        for (Theme.Mode mode : List.of(Theme.Mode.DARK, Theme.Mode.LIGHT)) {
            run(() -> window.getTheme().setMode(mode));
            layout();
            assertTrue(fx(() -> drawer.lookup(".top").getBoundsInParent().getHeight()) <= 32);
        }
        run(() -> {
            drawer.resize(900, drawer.getHeight());
            drawer.layout();
            Region container = (Region) drawer.getDrawerContent().getParent();
            assertEquals(700, container.getWidth(), 1);
            assertEquals(100, container.getLayoutX(), 1);
            Node toolbar = drawer.lookup(".state-machine-toolbar");
            Node scroll = drawer.lookup("#sm-graph-scroll");
            Bounds toolbarBounds = toolbar.localToScene(toolbar.getLayoutBounds());
            Bounds graphBounds = scroll.localToScene(scroll.getLayoutBounds());
            assertTrue(toolbarBounds.getMaxX() <= graphBounds.getMaxX());
            for (String id : List.of("#sm-machines", "#sm-create-machine", "#sm-delete-machine", "#sm-add-state")) {
                Node item = toolbar.lookup(id);
                assertTrue(item.localToScene(item.getLayoutBounds()).getMaxX() <= toolbarBounds.getMaxX(), id);
            }
            drawer.resize(1800, drawer.getHeight());
            drawer.layout();
            assertEquals(1600, container.getWidth(), 1);
            assertEquals(100, container.getLayoutX(), 1);
        });
    }

    @Test
    void drawerRoundsOnlyItsTopCorners() {
        open();
        run(() -> {
            Region left = (Region) window.getScene().lookup(".drawer-corner-left");
            Region right = (Region) window.getScene().lookup(".drawer-corner-right");
            CornerRadii leftRadii = left.getBackground().getFills().getFirst().getRadii();
            CornerRadii rightRadii = right.getBackground().getFills().getFirst().getRadii();
            assertEquals(12, leftRadii.getTopLeftHorizontalRadius());
            assertEquals(12, rightRadii.getTopRightHorizontalRadius());
            assertEquals(0, leftRadii.getBottomLeftHorizontalRadius());
            assertEquals(0, rightRadii.getBottomRightHorizontalRadius());
        });
    }

    @Test
    void drawerVeilBlocksInputAndRapidReopeningDoesNotCacheTheDrawer() {
        DrawerStackPane drawer = fx(() -> (DrawerStackPane) window.getScene().lookup("#state-machine-drawer"));
        run(() -> {
            drawer.setAnimateDrawer(true);
            drawer.setShowDrawer(true);
            drawer.setShowDrawer(false);
            drawer.setShowDrawer(true);
        });
        layout();
        GlassPane glass = fx(() -> (GlassPane) drawer.lookup(".state-machine-drawer-glass"));
        run(() -> {
            assertTrue(glass.isVisible());
            assertFalse(glass.isMouseTransparent());
            assertEquals(1, glass.getOpacity());
            Color veil = (Color) glass.getBackground().getFills().getFirst().getFill();
            assertEquals(0.5, veil.getOpacity(), 0.01);
            assertFalse(drawer.lookup(".drawer").isCache());
        });
        click(glass, 20, 20);
        assertFalse(fx(drawer::isShowDrawer));
        assertFalse(fx(glass::isVisible));
    }

    @Test
    void graphExpandsToFillLargerViewport() {
        run(() -> {
            StateMachineView editor = new StateMachineView();
            StackPane root = new StackPane(editor);
            Stage stage = new Stage();
            try {
                stage.setScene(new Scene(root, 1300, 900));
                stage.show();
                root.applyCss();
                root.layout();
                ScrollPane scroll = (ScrollPane) editor.lookup("#sm-graph-scroll");
                Region graph = (Region) scroll.getContent();
                assertTrue(scroll.getViewportBounds().getWidth() > 800);
                assertTrue(scroll.getViewportBounds().getHeight() > 600);
                assertEquals(scroll.getViewportBounds().getWidth(), graph.getWidth(), 1);
                assertEquals(scroll.getViewportBounds().getHeight(), graph.getHeight(), 1);
            } finally {
                stage.hide();
            }
        });
    }

    @Test
    void graphUsesViewportBoundedCanvasGridEvenForDistantStates() {
        StateMachine machine = new StateMachine("large", "idle",
                List.of(new StateMachine.State("idle", "a", false, 1_000_000, 1_000_000)), List.of());
        execute(Commands.setDocument("Large graph", animation -> animation
                .withMarkers(List.of(new Marker("a", 0, 1))).withStateMachines(List.of(machine))));
        open();
        ScrollPane scroll = fx(() -> (ScrollPane) window.getScene().lookup("#sm-graph-scroll"));
        assertNotNull(scroll);
        run(() -> {
            scroll.setHvalue(1);
            scroll.setVvalue(1);
        });
        layout();
        Node grid = fx(() -> window.getScene().lookup("#sm-grid"));
        assertNotNull(grid);
        assertTrue(fx(() -> grid.lookupAll(".canvas-grid").size()) > 10);
        assertTrue(fx(() -> grid.lookupAll(".canvas-grid").size()) < 200);
        assertTrue(fx(() -> ((Region) scroll.getContent()).getWidth()) > 1_000_000);
        run(() -> {
            assertTrue(grid.isMouseTransparent());
            assertTrue(grid.getLayoutX() > 900_000);
            assertTrue(grid.getLayoutY() > 900_000);
            assertSame(grid, ((Region) scroll.getContent()).getChildrenUnmodifiable().getFirst());
            Line major = (Line) grid.lookupAll(".canvas-grid-major").stream()
                    .filter(node -> ((Line) node).getStartX() == ((Line) node).getEndX())
                    .findFirst().orElseThrow();
            Node state = window.getScene().lookup("#sm-node-idle");
            assertEquals(0, Math.IEEEremainder(
                    grid.getLayoutX() + major.getStartX() - state.getLayoutX() - 0.5, 100), 0.51);
            Bounds viewport = scroll.lookup(".viewport").localToScene(
                    scroll.lookup(".viewport").getLayoutBounds());
            Bounds visibleLine = major.localToScene(major.getLayoutBounds());
            assertTrue(visibleLine.getMinX() >= viewport.getMinX() - 1);
            assertTrue(visibleLine.getMaxX() <= viewport.getMaxX() + 1);
        });
    }

    @Test
    void toolbarOpensDrawerWithoutReplacingCanvasAndDrawerFollowsActiveDocument() {
        Button openButton = fx(() -> (Button) window.getScene().lookup("#open-state-machines"));
        assertNotNull(openButton);
        assertEquals("State Models", fx(openButton::getText));
        assertNull(fx(openButton::getGraphic));
        DrawerStackPane drawer = fx(() -> (DrawerStackPane) window.getScene().lookup("#state-machine-drawer"));
        assertNotNull(drawer);
        assertFalse(fx(drawer::isShowDrawer));

        run(openButton::fire);
        assertTrue(fx(drawer::isShowDrawer));
        assertSame(window.getScene(), fx(canvas::getScene));
        StateMachineView view = (StateMachineView) drawer.getDrawerContent();
        assertSame(doc, fx(view::getDocument));

        EditorDocument other = EditorDocument.untitled();
        run(() -> {
            window.getWorkspace().add(other);
            window.getWorkspace().setActiveDocument(other);
        });
        assertSame(other, fx(view::getDocument));
        run(() -> ((Button) drawer.getToolbarItems().getFirst()).fire());
        assertFalse(fx(drawer::isShowDrawer));
        assertSame(window.getScene(), fx(canvas::getScene));
    }

    @Test
    void stateMachineToolbarButtonIsDisabledWithoutADocument() {
        Button openButton = fx(() -> (Button) window.getScene().lookup("#open-state-machines"));
        assertNotNull(openButton);
        run(openButton::fire);
        run(() -> window.getWorkspace().remove(doc));
        assertTrue(fx(openButton::isDisable));
        assertFalse(fx(() -> ((DrawerStackPane) window.getScene()
                .lookup("#state-machine-drawer")).isShowDrawer()));
    }

    @Test
    void graphFillsEditorWidthWithoutSidebar() {
        open();
        for (Theme.Mode mode : List.of(Theme.Mode.DARK, Theme.Mode.LIGHT)) {
            run(() -> window.getTheme().setMode(mode));
            layout();
            run(() -> {
                Region editor = (Region) window.getScene().lookup("#state-machine-view");
                Region graph = (Region) window.getScene().lookup("#sm-graph-scroll");
                assertNull(window.getScene().lookup("#sm-inspector"));
                assertEquals(editor.getWidth() - 24, graph.getWidth(), 1);
            });
        }
    }

    @Test
    void toolbarFloatsOverGraph() {
        open();
        Node scroll = fx(() -> window.getScene().lookup("#sm-graph-scroll"));
        Node toolbar = fx(() -> window.getScene().lookup(".state-machine-toolbar"));
        assertSame(fx(scroll::getParent), fx(toolbar::getParent));
        assertTrue(fx(() -> toolbar.localToScene(toolbar.getBoundsInLocal()).getMaxX()
                <= scroll.localToScene(scroll.getBoundsInLocal()).getMaxX()));
        assertNull(fx(() -> window.getScene().lookup("#sm-add-transition")));
    }

    @Test
    void transitionsMeetCardEdgesAndArrowheadsFollowCurves() {
        StateMachine machine = new StateMachine("geometry", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80),
                        new StateMachine.State("b", "marker", false, 350, 260)),
                List.of(new StateMachine.Transition("a", "b", "go"),
                        new StateMachine.Transition("b", "a", "back"),
                        new StateMachine.Transition("a", "a", "again")));
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        run(() -> {
            Node aNode = window.getScene().lookup("#sm-node-a");
            Node bNode = window.getScene().lookup("#sm-node-b");
            Bounds a = aNode.localToParent(aNode.getLayoutBounds());
            Bounds b = bNode.localToParent(bNode.getLayoutBounds());
            for (int i = 0; i < 2; i++) {
                Group edge = (Group) window.getScene().lookup("#sm-edge-" + i);
                QuadCurve curve = (QuadCurve) edge.getChildren().get(0);
                assertOnEdge(i == 0 ? a : b, curve.getStartX(), curve.getStartY());
                assertOnEdge(i == 0 ? b : a, curve.getEndX(), curve.getEndY());
                assertArrowFollows((Polygon) edge.getChildren().get(1),
                        curve.getEndX() - curve.getControlX(), curve.getEndY() - curve.getControlY());
            }

            Group loopEdge = (Group) window.getScene().lookup("#sm-edge-2");
            CubicCurve loop = (CubicCurve) loopEdge.getChildren().get(0);
            assertOnEdge(a, loop.getStartX(), loop.getStartY());
            assertOnEdge(a, loop.getEndX(), loop.getEndY());
            assertArrowFollows((Polygon) loopEdge.getChildren().get(1),
                    loop.getEndX() - loop.getControlX2(), loop.getEndY() - loop.getControlY2());
        });
    }

    @Test
    void transitionLabelsClearVerticalHorizontalAndLoopCurves() {
        StateMachine machine = new StateMachine("geometry", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80),
                        new StateMachine.State("b", "marker", false, 50, 380),
                        new StateMachine.State("c", "marker", false, 400, 80)),
                List.of(new StateMachine.Transition("a", "b", "downward event"),
                        new StateMachine.Transition("b", "a", "upward event"),
                        new StateMachine.Transition("a", "c", "horizontal event"),
                        new StateMachine.Transition("a", "a", "loop event")));
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        run(() -> {
            for (int i = 0; i < 2; i++) {
                Group edge = (Group) window.getScene().lookup("#sm-edge-" + i);
                QuadCurve curve = (QuadCurve) edge.getChildren().getFirst();
                Bounds label = ((Text) edge.getChildren().get(2)).getBoundsInParent();
                double midX = (curve.getStartX() + 2 * curve.getControlX() + curve.getEndX()) / 4;
                assertTrue(label.getMinX() >= midX + 6 || label.getMaxX() <= midX - 6,
                        "vertical transition label must clear the line");
            }
            Group horizontal = (Group) window.getScene().lookup("#sm-edge-2");
            QuadCurve curve = (QuadCurve) horizontal.getChildren().getFirst();
            Bounds label = horizontal.getChildren().get(2).getBoundsInParent();
            double midY = (curve.getStartY() + 2 * curve.getControlY() + curve.getEndY()) / 4;
            assertTrue(label.getMaxY() <= midY - 6, "horizontal label must clear the line");

            Group loop = (Group) window.getScene().lookup("#sm-edge-3");
            CubicCurve loopCurve = (CubicCurve) loop.getChildren().getFirst();
            double loopMidY = (loopCurve.getStartY() + 3 * loopCurve.getControlY1()
                    + 3 * loopCurve.getControlY2() + loopCurve.getEndY()) / 8;
            assertTrue(loop.getChildren().get(2).getBoundsInParent().getMaxY() <= loopMidY - 6,
                    "loop label must clear the curve");
        });
    }

    private static void assertOnEdge(Bounds bounds, double x, double y) {
        assertTrue(x >= bounds.getMinX() - 0.01 && x <= bounds.getMaxX() + 0.01
                && y >= bounds.getMinY() - 0.01 && y <= bounds.getMaxY() + 0.01);
        assertTrue(Math.abs(x - bounds.getMinX()) < 0.01 || Math.abs(x - bounds.getMaxX()) < 0.01
                || Math.abs(y - bounds.getMinY()) < 0.01 || Math.abs(y - bounds.getMaxY()) < 0.01);
    }

    private static void assertArrowFollows(Polygon arrow, double dx, double dy) {
        List<Double> points = arrow.getPoints();
        double ax = points.get(0) - (points.get(2) + points.get(4)) / 2;
        double ay = points.get(1) - (points.get(3) + points.get(5)) / 2;
        assertEquals(0, (ax * dy - ay * dx) / Math.hypot(dx, dy), 0.01);
        assertTrue(ax * dx + ay * dy > 0);
    }

    @Test
    void draggingConnectionPromptsAndCreatesUndoableTransition() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80),
                        new StateMachine.State("b", "marker", false, 350, 80)), List.of());
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        Node handle = fx(() -> window.getScene().lookup("#sm-connect-a"));
        assertNotNull(handle);
        Node targetNode = fx(() -> window.getScene().lookup("#sm-node-b"));
        Point2D targetPoint = fx(() -> handle.sceneToLocal(targetNode.localToScene(
                targetNode.getLayoutBounds().getCenterX(), targetNode.getLayoutBounds().getCenterY())));
        press(handle, 0, 0, Keys.NONE);
        dragTo(handle, targetPoint.getX(), targetPoint.getY(), Keys.NONE);
        assertNotNull(fx(() -> window.getScene().lookup("#sm-transition-preview")));
        release(handle, targetPoint.getX(), targetPoint.getY(), Keys.NONE);
        assertNotNull(fx(() -> window.getScene().lookup("#sm-new-transition-event")));
        run(() -> ((TextField) window.getScene().lookup("#sm-new-transition-event")).setText("go"));
        fire("sm-transition-confirm");
        assertEquals(List.of(new StateMachine.Transition("a", "b", "go")),
                doc.getAnimation().stateMachines().getFirst().transitions());
        run(doc::undo);
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
        run(doc::redo);
        assertEquals(1, doc.getAnimation().stateMachines().getFirst().transitions().size());
    }

    private void open() {
        run(() -> {
            ((DrawerStackPane) window.getScene().lookup("#state-machine-drawer")).setAnimateDrawer(false);
            window.menuItem("menu-view-state-machines").fire();
        });
        layout();
    }

    private void fire(String id) {
        run(() -> ((Button) window.getScene().lookup("#" + id)).fire());
        layout();
    }

    private void closeDrawer() {
        run(() -> ((Button) ((DrawerStackPane) window.getScene().lookup("#state-machine-drawer"))
                .getToolbarItems().getFirst()).fire());
        layout();
    }

    private void startTransition(String source, String destination) {
        Node sourceNode = fx(() -> window.getScene().getRoot().lookupAll(".state-machine-node").stream()
                .filter(node -> ("sm-node-" + source).equals(node.getId())).findFirst().orElseThrow());
        Node targetNode = fx(() -> window.getScene().getRoot().lookupAll(".state-machine-node").stream()
                .filter(node -> ("sm-node-" + destination).equals(node.getId())).findFirst().orElseThrow());
        Node handle = fx(() -> sourceNode.lookup(".state-machine-connector"));
        Point2D targetPoint = fx(() -> handle.sceneToLocal(targetNode.localToScene(
                targetNode.getLayoutBounds().getCenterX(), targetNode.getLayoutBounds().getCenterY())));
        press(handle, 0, 0, Keys.NONE);
        dragTo(handle, targetPoint.getX(), targetPoint.getY(), Keys.NONE);
        release(handle, targetPoint.getX(), targetPoint.getY(), Keys.NONE);
    }

    private void createTransition(String source, String destination, String event) {
        startTransition(source, destination);
        run(() -> ((TextField) window.getScene().lookup("#sm-new-transition-event")).setText(event));
        fire("sm-transition-confirm");
    }

    @Test
    void selfTransitionCanBeCancelledOrCreatedOnPlaybackCompletion() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80)), List.of());
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        startTransition("a", "a");
        fire("sm-transition-cancel");
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
        assertFalse(fx(() -> window.getScene().lookup("#sm-transition-prompt").isVisible()));
        createTransition("a", "a", "");
        assertEquals(List.of(new StateMachine.Transition("a", "a", null)),
                doc.getAnimation().stateMachines().getFirst().transitions());
        run(doc::undo);
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
    }

    @Test
    void clickingConnectorOrDroppingOnEmptySpaceDoesNotCreateTransition() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80)), List.of());
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        Node handle = fx(() -> window.getScene().lookup("#sm-connect-a"));
        press(handle, 0, 0, Keys.NONE);
        release(handle, 0, 0, Keys.NONE);
        assertFalse(fx(() -> window.getScene().lookup("#sm-transition-prompt").isVisible()));
        press(handle, 0, 0, Keys.NONE);
        dragTo(handle, 200, 200, Keys.NONE);
        release(handle, 200, 200, Keys.NONE);
        assertFalse(fx(() -> window.getScene().lookup("#sm-transition-prompt").isVisible()));
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
    }

    @Test
    void duplicateTriggerKeepsPromptOpenWithoutChangingDocument() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80),
                        new StateMachine.State("b", "marker", false, 350, 80)),
                List.of(new StateMachine.Transition("a", "b", "go")));
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        createTransition("a", "b", "go");
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
        assertTrue(fx(() -> window.getScene().lookup("#sm-transition-prompt").isVisible()));
        assertTrue(fx(() -> ((Label) window.getScene().lookup("#sm-transition-error")).getText())
                .contains("Duplicate"));
    }

    @Test
    void changingDocumentsDismissesPendingTransition() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80)), List.of());
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        startTransition("a", "a");
        EditorDocument other = EditorDocument.untitled();
        run(() -> {
            window.getWorkspace().add(other);
            window.getWorkspace().setActiveDocument(other);
        });
        assertFalse(fx(() -> window.getScene().lookup("#sm-transition-prompt").isVisible()));
        fire("sm-transition-confirm");
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
        assertTrue(other.getAnimation().stateMachines().isEmpty());
    }

    @Test
    void edgesFollowStateDuringDrag() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80),
                        new StateMachine.State("b", "marker", false, 350, 260)),
                List.of(new StateMachine.Transition("a", "b", "go")));
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        Node state = fx(() -> window.getScene().lookup("#sm-node-a"));
        press(state, 20, 20, Keys.NONE);
        dragTo(state, 70, 50, Keys.NONE);
        run(() -> {
            QuadCurve curve = (QuadCurve) ((Group) window.getScene().lookup("#sm-edge-0")).getChildren().getFirst();
            assertOnEdge(state.localToParent(state.getLayoutBounds()), curve.getStartX(), curve.getStartY());
        });
        release(state, 70, 50, Keys.NONE);
    }

    @Test
    void graphDisplaysMarkerLabelAndOmitsDuplicatedInspectorControls() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", true, 50, 80)), List.of());
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        Label detail = fx(() -> (Label) window.getScene().lookup(".state-machine-node-detail"));
        assertEquals("Marker: marker", fx(detail::getText));
        assertTrue(fx(() -> ((CheckBox) window.getScene().lookup(".state-machine-loop")).isSelected()));
        for (String id : List.of("sm-states", "sm-delete-state", "sm-transition-list", "sm-delete-transition")) {
            assertNull(fx(() -> window.getScene().lookup("#" + id)), id);
        }
    }

    @Test
    void selectedGraphStateAndTransitionCanBeDeletedAndUndone() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80),
                        new StateMachine.State("b", "marker", false, 350, 80)),
                List.of(new StateMachine.Transition("a", "b", "go")));
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        Node edge = fx(() -> window.getScene().lookup("#sm-edge-0"));
        click(edge, 0, 0, Keys.NONE);
        key(KeyCode.DELETE);
        assertTrue(doc.getAnimation().stateMachines().getFirst().transitions().isEmpty());
        run(doc::undo);
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
        Node state = fx(() -> window.getScene().lookup("#sm-node-b"));
        click(state, 20, 20, Keys.NONE);
        key(KeyCode.BACK_SPACE);
        assertEquals(1, doc.getAnimation().stateMachines().getFirst().states().size());
        assertTrue(doc.getAnimation().stateMachines().getFirst().transitions().isEmpty());
        run(doc::undo);
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
    }

    @Test
    void graphContextMenuDeletesTheRightClickedItem() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80),
                        new StateMachine.State("b", "marker", false, 350, 80)),
                List.of(new StateMachine.Transition("a", "b", "go")));
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        Node state = fx(() -> window.getScene().lookup("#sm-node-b"));
        contextAction(state, "Delete State");
        assertEquals(List.of("a"), doc.getAnimation().stateMachines().getFirst().states().stream()
                .map(StateMachine.State::name).toList());
        run(doc::undo);
        Node edge = fx(() -> window.getScene().lookup("#sm-edge-0"));
        contextAction(edge, "Delete Transition");
        assertTrue(doc.getAnimation().stateMachines().getFirst().transitions().isEmpty());
        run(doc::undo);
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
    }

    @Test
    void deletingTextDoesNotDeleteGraphSelectionAndLastStateCannotBeDeleted() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80)), List.of());
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        Node state = fx(() -> window.getScene().lookup("#sm-node-a"));
        click(state, 20, 20, Keys.NONE);
        contextAction(state, "Rename State...");
        TextField field = fx(() -> (TextField) window.getScene().lookup("#sm-edit-value"));
        run(() -> {
            field.requestFocus();
            field.setText("ab");
            field.positionCaret(2);
        });
        key(KeyCode.BACK_SPACE);
        assertEquals("a", fx(field::getText));
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
        fire("sm-edit-cancel");
        click(state, 20, 20, Keys.NONE);
        key(KeyCode.DELETE);
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
        assertTrue(fx(() -> ((Label) window.getScene().lookup("#sm-message")).getText()).contains("needs a state"));
    }

    @Test
    void clickingConnectorFocusesGraphForDeletion() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 50, 80),
                        new StateMachine.State("b", "marker", false, 350, 80)), List.of());
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        run(() -> window.getScene().lookup("#sm-machines").requestFocus());
        Node connector = fx(() -> window.getScene().lookup("#sm-connect-b"));
        click(connector, 0, 0, Keys.NONE);
        key(KeyCode.DELETE);
        assertEquals(List.of("a"), doc.getAnimation().stateMachines().getFirst().states().stream()
                .map(StateMachine.State::name).toList());
    }

    @Test
    void shiftSelectionMovesStatesTogetherOnTheVisibleGridAndUndoRestoresThem() {
        StateMachine machine = threeStates();
        open();
        Node a = fx(() -> window.getScene().lookup("#sm-node-a"));
        Node b = fx(() -> window.getScene().lookup("#sm-node-b"));
        click(a, 20, 20, Keys.NONE);
        click(b, 20, 20, Keys.SHIFT);
        assertTrue(isSelected(a));
        assertTrue(isSelected(b));
        press(a, 20, 20, Keys.NONE);
        dragTo(a, 55, 43, Keys.NONE);
        release(a, 55, 43, Keys.NONE);
        StateMachine moved = doc.getAnimation().stateMachines().getFirst();
        assertEquals(40, moved.states().get(0).x() - machine.states().get(0).x(), 0.01);
        assertEquals(20, moved.states().get(0).y() - machine.states().get(0).y(), 0.01);
        assertEquals(40, moved.states().get(1).x() - machine.states().get(1).x(), 0.01);
        assertEquals(20, moved.states().get(1).y() - machine.states().get(1).y(), 0.01);
        assertEquals(machine.states().get(2), moved.states().get(2));
        run(doc::undo);
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
    }

    @Test
    void marqueeSelectsStatesAndDeletesThemAsOneUndoableEdit() {
        StateMachine machine = threeStates();
        open();
        Node graph = fx(() -> window.getScene().lookup("#sm-graph"));
        drag(graph, 70, 160, 470, 260);
        Node a = fx(() -> window.getScene().lookup("#sm-node-a"));
        Node b = fx(() -> window.getScene().lookup("#sm-node-b"));
        Node c = fx(() -> window.getScene().lookup("#sm-node-c"));
        assertTrue(isSelected(a));
        assertTrue(isSelected(b));
        assertFalse(isSelected(c));
        key(KeyCode.DELETE);
        assertEquals(List.of("c"), doc.getAnimation().stateMachines().getFirst().states().stream()
                .map(StateMachine.State::name).toList());
        run(doc::undo);
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
    }

    @Test
    void gridSnapRemainsAlignedWhenMovingIntoNegativeDocumentCoordinates() {
        threeStates();
        open();
        Node a = fx(() -> window.getScene().lookup("#sm-node-a"));
        press(a, 20, 20, Keys.NONE);
        dragTo(a, -180, 20, Keys.NONE);
        release(a, -180, 20, Keys.NONE);
        StateMachine.State moved = doc.getAnimation().stateMachines().getFirst().states().getFirst();
        assertEquals(-20, moved.x(), 0.01);
        Node movedNode = fx(() -> window.getScene().lookup("#sm-node-a"));
        assertEquals(0, moved.x() % 20, 0.01);
        assertNotNull(movedNode);
    }

    @Test
    void controlDisablesSnappingWhileDragging() {
        StateMachine machine = threeStates();
        open();
        Node a = fx(() -> window.getScene().lookup("#sm-node-a"));
        press(a, 20, 20, Keys.NONE);
        run(() -> {
            Point2D scene = a.localToScene(55, 43);
            Point2D screen = a.localToScreen(55, 43);
            Event.fireEvent(a, new MouseEvent(MouseEvent.MOUSE_DRAGGED, scene.getX(), scene.getY(),
                    screen.getX(), screen.getY(), MouseButton.PRIMARY, 1, false, true, false, false,
                    true, false, false, false, false, false, null));
        });
        release(a, 55, 43, Keys.NONE);
        StateMachine.State moved = doc.getAnimation().stateMachines().getFirst().states().getFirst();
        assertEquals(machine.states().getFirst().x() + 35, moved.x(), 0.01);
        assertEquals(machine.states().getFirst().y() + 23, moved.y(), 0.01);
    }

    @Test
    void draggingAStaleStateCannotRecreateEdgesAfterTheDocumentChanges() {
        threeStates();
        open();
        Node state = fx(() -> window.getScene().lookup("#sm-node-a"));
        press(state, 20, 20, Keys.NONE);
        StateMachine replacement = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 60, 80)), List.of());
        execute(Commands.setDocument("Replace machine", animation -> animation.withStateMachines(List.of(replacement))));
        dragTo(state, 60, 30, Keys.NONE);
        release(state, 60, 30, Keys.NONE);
        assertNull(fx(() -> window.getScene().lookup("#sm-edge-0")));
        assertEquals(replacement, doc.getAnimation().stateMachines().getFirst());
    }

    @Test
    void shiftClickCanDeselectOneStateWithoutChangingTheOthers() {
        threeStates();
        open();
        Node a = fx(() -> window.getScene().lookup("#sm-node-a"));
        Node b = fx(() -> window.getScene().lookup("#sm-node-b"));
        click(a, 20, 20, Keys.NONE);
        click(b, 20, 20, Keys.SHIFT);
        click(b, 20, 20, Keys.SHIFT);
        assertTrue(isSelected(a));
        assertFalse(isSelected(b));
        key(KeyCode.DELETE);
        assertEquals(List.of("b", "c"), doc.getAnimation().stateMachines().getFirst().states().stream()
                .map(StateMachine.State::name).toList());
    }

    @Test
    void graphicalAreaHasPaddingBorderAndStateShadows() {
        threeStates();
        open();
        run(() -> {
            Region editor = (Region) window.getScene().lookup("#state-machine-view");
            Region scroll = (Region) window.getScene().lookup("#sm-graph-scroll");
            Node state = window.getScene().lookup("#sm-node-a");
            assertTrue(editor.localToScene(editor.getBoundsInLocal()).getMaxY()
                    - scroll.localToScene(scroll.getBoundsInLocal()).getMaxY() >= 8);
            assertNotNull(scroll.getBorder());
            assertNotNull(state.getEffect());
        });
    }

    @Test
    void graphReplacesSidebarWithContextEditingAndLoopCheckbox() {
        threeStates();
        execute(Commands.setDocument("Add marker", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1), new Marker("other", 1, 2)))));
        open();
        assertNull(fx(() -> window.getScene().lookup("#sm-inspector")));
        Node a = fx(() -> window.getScene().lookup("#sm-node-a"));
        CheckBox loop = fx(() -> (CheckBox) a.lookup(".state-machine-loop"));
        assertNotNull(loop);
        click(loop, 6, 6, Keys.NONE);
        assertTrue(doc.getAnimation().stateMachines().getFirst().states().getFirst().loop());
        run(doc::undo);
        assertFalse(doc.getAnimation().stateMachines().getFirst().states().getFirst().loop());

        contextAction(fx(() -> window.getScene().lookup("#sm-node-b")), "Marker", "other");
        assertEquals("other", doc.getAnimation().stateMachines().getFirst().states().get(1).marker());
        contextAction(fx(() -> window.getScene().lookup("#sm-node-b")), "Set Initial State");
        assertEquals("b", doc.getAnimation().stateMachines().getFirst().initialState());
        contextAction(fx(() -> window.getScene().lookup("#sm-node-b")), "Rename State...");
        editValue("renamed");
        assertEquals("renamed", doc.getAnimation().stateMachines().getFirst().initialState());
        assertEquals("renamed", doc.getAnimation().stateMachines().getFirst().transitions().getFirst().target());
        contextAction(fx(() -> window.getScene().lookup("#sm-edge-0")), "Edit Event...");
        editValue("next");
        assertEquals("next", doc.getAnimation().stateMachines().getFirst().transitions().getFirst().event());
        contextAction(fx(() -> window.getScene().lookup("#sm-edge-0")), "Target", "c");
        assertEquals("c", doc.getAnimation().stateMachines().getFirst().transitions().getFirst().target());
        contextAction(fx(() -> window.getScene().lookup("#sm-graph")), "Rename Machine...");
        editValue("new machine");
        assertEquals("new machine", doc.getAnimation().stateMachines().getFirst().name());
    }

    @Test
    void loopCheckboxRejectsPlaybackFinishedTransitions() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 60, 80),
                        new StateMachine.State("b", "marker", false, 260, 80)),
                List.of(new StateMachine.Transition("a", "b", null)));
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        open();
        CheckBox loop = fx(() -> (CheckBox) window.getScene().lookup("#sm-node-a .state-machine-loop"));
        assertNotNull(loop);
        run(loop::fire);
        assertFalse(fx(loop::isSelected));
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
        assertTrue(fx(() -> ((Label) window.getScene().lookup("#sm-message")).getText()).contains("Looping"));
    }

    private void editValue(String value) {
        run(() -> ((TextField) window.getScene().lookup("#sm-edit-value")).setText(value));
        fire("sm-edit-confirm");
    }

    private void contextAction(Node node, String... path) {
        run(() -> {
            Point2D point = node.localToScreen(10, 10);
            Event.fireEvent(node, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                    10, 10, point.getX(), point.getY(), false, null));
            ContextMenu menu = Window.getWindows().stream().filter(ContextMenu.class::isInstance)
                    .map(ContextMenu.class::cast).filter(Window::isShowing).findFirst().orElseThrow();
            List<MenuItem> items = menu.getItems();
            MenuItem item = null;
            for (String text : path) {
                item = items.stream().filter(candidate -> text.equals(candidate.getText())).findFirst().orElseThrow();
                if (item instanceof Menu subMenu) items = subMenu.getItems();
            }
            item.fire();
            menu.hide();
        });
        layout();
    }

    private StateMachine threeStates() {
        StateMachine machine = new StateMachine("machine", "a",
                List.of(new StateMachine.State("a", "marker", false, 60, 80),
                        new StateMachine.State("b", "marker", false, 260, 80),
                        new StateMachine.State("c", "marker", false, 600, 80)),
                List.of(new StateMachine.Transition("a", "b", "go")));
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
        return machine;
    }

    private boolean isSelected(Node node) {
        return fx(() -> node.getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")));
    }

    @Test
    void graphCreatesStatesAndTransitionsWithUndo() {
        execute(Commands.setDocument("Markers", animation -> animation.withMarkers(
                List.of(new Marker("idle", 0, 1), new Marker("busy", 1, 2)))));
        open();
        fire("sm-create-machine");
        fire("sm-add-state");
        Node state = fx(() -> window.getScene().getRoot().lookupAll(".state-machine-node").stream()
                .filter(node -> "sm-node-State 2".equals(node.getId())).findFirst().orElseThrow());
        contextAction(state, "Marker", "busy");
        state = fx(() -> window.getScene().getRoot().lookupAll(".state-machine-node").stream()
                .filter(node -> "sm-node-State 2".equals(node.getId())).findFirst().orElseThrow());
        contextAction(state, "Rename State...");
        editValue("Busy");

        StateMachine machine = doc.getAnimation().stateMachines().getFirst();
        assertEquals(List.of("State 1", "Busy"), machine.states().stream().map(StateMachine.State::name).toList());
        assertEquals("busy", machine.states().get(1).marker());
        assertNotNull(fx(() -> window.getScene().lookup("#sm-node-Busy")));

        createTransition("Busy", "State 1", "done");
        assertEquals(List.of(new StateMachine.Transition("Busy", "State 1", "done")),
                doc.getAnimation().stateMachines().getFirst().transitions());
        assertNotNull(fx(() -> window.getScene().lookup("#sm-edge-0")));

        run(doc::undo);
        assertTrue(doc.getAnimation().stateMachines().getFirst().transitions().isEmpty());
        run(doc::redo);
        assertEquals(1, doc.getAnimation().stateMachines().getFirst().transitions().size());
    }

    @Test
    void missingMarkersAreReportedAndMachineCreationRequiresAMarker() {
        open();
        fire("sm-create-machine");
        assertTrue(doc.getAnimation().stateMachines().isEmpty());
        assertTrue(fx(() -> ((Label) window.getScene().lookup("#sm-message")).getText()).contains("marker"));

        execute(Commands.setDocument("Marker", animation -> animation.withMarkers(List.of(new Marker("a", 0, 1)))));
        fire("sm-create-machine");
        execute(Commands.setDocument("Remove marker", animation -> animation.withMarkers(List.of())));
        assertTrue(fx(() -> ((Label) window.getScene().lookup("#sm-message")).getText()).contains("marker"));
    }

    @Test
    void loopingStateRejectsCompletionTransitionAndCanBecomeInitial() {
        execute(Commands.setDocument("Marker", animation -> animation.withMarkers(List.of(new Marker("a", 0, 1)))));
        open();
        fire("sm-create-machine");
        fire("sm-add-state");
        Node state = fx(() -> window.getScene().getRoot().lookupAll(".state-machine-node").stream()
                .filter(node -> "sm-node-State 2".equals(node.getId())).findFirst().orElseThrow());
        contextAction(state, "Set Initial State");
        state = fx(() -> window.getScene().getRoot().lookupAll(".state-machine-node").stream()
                .filter(node -> "sm-node-State 2".equals(node.getId())).findFirst().orElseThrow());
        Node currentState = state;
        run(() -> ((CheckBox) currentState.lookup(".state-machine-loop")).fire());
        assertEquals("State 2", doc.getAnimation().stateMachines().getFirst().initialState());
        createTransition("State 2", "State 1", "");
        assertTrue(doc.getAnimation().stateMachines().getFirst().transitions().isEmpty());
        assertTrue(fx(() -> ((Label) window.getScene().lookup("#sm-transition-error")).getText()).contains("Looping"));
    }

    @Test
    void deletingStateRemovesItsTransitionsAndUndoRestoresThem() {
        execute(Commands.setDocument("Marker", animation -> animation.withMarkers(List.of(new Marker("a", 0, 1)))));
        open();
        fire("sm-create-machine");
        fire("sm-add-state");
        createTransition("State 2", "State 1", "go");
        StateMachine before = doc.getAnimation().stateMachines().getFirst();
        Node state = fx(() -> window.getScene().getRoot().lookupAll(".state-machine-node").stream()
                .filter(node -> "sm-node-State 2".equals(node.getId())).findFirst().orElseThrow());
        click(state, 20, 20, Keys.NONE);
        key(KeyCode.DELETE);
        assertEquals(1, doc.getAnimation().stateMachines().getFirst().states().size());
        assertTrue(doc.getAnimation().stateMachines().getFirst().transitions().isEmpty());
        run(doc::undo);
        assertEquals(before, doc.getAnimation().stateMachines().getFirst());
    }

    @Test
    void draggingStateIsUndoableAndReturningToCanvasKeepsTheDocument() {
        execute(Commands.setDocument("Marker", animation -> animation.withMarkers(List.of(new Marker("a", 0, 1)))));
        open();
        fire("sm-create-machine");
        StateMachine before = doc.getAnimation().stateMachines().getFirst();
        Node state = fx(() -> window.getScene().lookup(".state-machine-node"));
        assertNotNull(state);
        drag(state, 20, 20, 80, 65);
        StateMachine moved = doc.getAnimation().stateMachines().getFirst();
        assertTrue(moved.states().getFirst().x() > before.states().getFirst().x());
        assertTrue(moved.states().getFirst().y() > before.states().getFirst().y());
        run(doc::undo);
        assertEquals(before, doc.getAnimation().stateMachines().getFirst());
        closeDrawer();
        assertNotNull(fx(() -> window.getCanvasView().getScene()));
    }

    @Test
    void graphEditingDoesNotDeleteOrDuplicateHiddenCanvasSelection() {
        add(rect("shape", 0, 0, 50, 50));
        select("shape");
        open();
        run(() -> window.getScene().getRoot().requestFocus());
        run(() -> window.menuItem("menu-edit-duplicate").fire());
        assertEquals(1, doc.getAnimation().layers().size());
        run(() -> window.menuItem("menu-edit-delete").fire());
        assertEquals(List.of("shape"), doc.getAnimation().layers().stream().map(layer -> layer.id()).toList());

        closeDrawer();
        select("shape");
        run(() -> window.menuItem("menu-edit-delete").fire());
        assertTrue(doc.getAnimation().layers().isEmpty());
    }

    @Test
    void overlappingTransitionsCanBeSelectedAndEditedIndividually() {
        StateMachine machine = new StateMachine("button", "idle",
                List.of(new StateMachine.State("idle", "a", false, 50, 80),
                        new StateMachine.State("busy", "a", false, 260, 80)),
                List.of(new StateMachine.Transition("idle", "busy", "start"),
                        new StateMachine.Transition("idle", "busy", "retry")));
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("a", 0, 1))).withStateMachines(List.of(machine))));
        open();
        Node firstEdge = fx(() -> window.getScene().lookup("#sm-edge-0"));
        Node secondEdge = fx(() -> window.getScene().lookup("#sm-edge-1"));
        assertTrue(fx(() -> firstEdge.getBoundsInParent().getMinY()
                != secondEdge.getBoundsInParent().getMinY()));
        contextAction(secondEdge, "Edit Event...");
        editValue("again");
        assertEquals("start", doc.getAnimation().stateMachines().getFirst().transitions().get(0).event());
        assertEquals("again", doc.getAnimation().stateMachines().getFirst().transitions().get(1).event());
        run(doc::undo);
        assertEquals(machine, doc.getAnimation().stateMachines().getFirst());
    }

    @Test
    void renamedStateKeepsTransitionsAndSurvivesSaving() throws Exception {
        StateMachine machine = new StateMachine("button", "idle",
                List.of(new StateMachine.State("idle", "a", false, 50, 80),
                        new StateMachine.State("busy", "a", false, 260, 80)),
                List.of(new StateMachine.Transition("idle", "busy", "start"),
                        new StateMachine.Transition("busy", "idle", null)));
        execute(Commands.setDocument("Machine", animation -> animation
                .withMarkers(List.of(new Marker("a", 0, 1))).withStateMachines(List.of(machine))));
        open();
        contextAction(fx(() -> window.getScene().lookup("#sm-node-idle")), "Rename State...");
        editValue("ready");
        StateMachine renamed = doc.getAnimation().stateMachines().getFirst();
        assertEquals("ready", renamed.initialState());
        assertEquals(List.of(new StateMachine.Transition("ready", "busy", "start"),
                new StateMachine.Transition("busy", "ready", null)), renamed.transitions());
        var path = dir.resolve("machine.afx");
        AnimationIO.write(doc.getFileContent(), path);
        var saved = AnimationIO.read(path);
        assertEquals(List.of(renamed), saved.animation().stateMachines());
        run(() -> {
            AnimationPlayer player = new AnimationPlayer(saved);
            StateMachineController controller = new StateMachineController(player, saved.animation().stateMachines().getFirst());
            try {
                controller.start();
                assertTrue(controller.send("start"));
                assertEquals("busy", controller.getState());
                assertEquals("a", player.getActiveMarker());
            } finally {
                controller.stop();
                player.dispose();
            }
        });
    }
}
