package com.dlsc.animatorfx.editor.ui;

import com.dlsc.animatorfx.editor.canvas.CanvasGrid;
import com.dlsc.animatorfx.model.StateMachine;
import com.dlsc.animatorfx.model.Vec2;
import javafx.beans.InvalidationListener;
import javafx.css.PseudoClass;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurve;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.QuadCurve;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/** Draws and selects graph elements; document edits remain the responsibility of the view. */
final class StateMachineGraph extends Pane {

    private static final double NODE_WIDTH = 150;
    private static final double NODE_HEIGHT = 82;
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

    private final BiConsumer<String, Boolean> selectState;
    private final IntConsumer selectTransition;
    private final Consumer<Set<String>> selectStates;
    private final Consumer<Map<String, Point2D>> moveStates;
    private final BiConsumer<String, String> createTransition;
    private final Runnable deleteSelection;
    private final BiPredicate<String, Boolean> changeLoop;
    private final Function<String, ContextMenu> stateMenu;
    private final IntFunction<ContextMenu> transitionMenu;
    private final Supplier<ContextMenu> machineMenu;
    private final CanvasGrid grid = new CanvasGrid();
    private ScrollPane viewport;
    private Set<String> selectedStates = Set.of();
    private int selectedTransition = -1;
    private double offsetX;
    private double offsetY;

    StateMachineGraph(BiConsumer<String, Boolean> selectState, IntConsumer selectTransition,
                      Consumer<Set<String>> selectStates, Consumer<Map<String, Point2D>> moveStates,
                      BiConsumer<String, String> createTransition,
                      Runnable deleteSelection, BiPredicate<String, Boolean> changeLoop,
                      Function<String, ContextMenu> stateMenu, IntFunction<ContextMenu> transitionMenu,
                      Supplier<ContextMenu> machineMenu) {
        this.selectState = selectState;
        this.selectTransition = selectTransition;
        this.selectStates = selectStates;
        this.moveStates = moveStates;
        this.createTransition = createTransition;
        this.deleteSelection = deleteSelection;
        this.changeLoop = changeLoop;
        this.stateMenu = stateMenu;
        this.transitionMenu = transitionMenu;
        this.machineMenu = machineMenu;
        setId("sm-graph");
        setFocusTraversable(true);
        getStyleClass().add("state-machine-graph");
        grid.setId("sm-grid");
        setOnKeyPressed(e -> {
            if ((e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE)
                    && !e.isShortcutDown() && !e.isAltDown() && !e.isControlDown() && !e.isMetaDown()) {
                deleteSelection.run();
                e.consume();
            }
        });
        Rectangle marquee = new Rectangle();
        marquee.setMouseTransparent(true);
        marquee.getStyleClass().add("state-machine-marquee");
        double[] start = new double[2];
        setOnMousePressed(e -> {
            if (e.getTarget() != this || e.getButton() != MouseButton.PRIMARY) return;
            requestFocus();
            Point2D point = sceneToLocal(e.getSceneX(), e.getSceneY());
            start[0] = point.getX();
            start[1] = point.getY();
            marquee.setX(start[0]);
            marquee.setY(start[1]);
            marquee.setWidth(0);
            marquee.setHeight(0);
            getChildren().add(marquee);
            e.consume();
        });
        setOnMouseDragged(e -> {
            if (!getChildren().contains(marquee)) return;
            Point2D point = sceneToLocal(e.getSceneX(), e.getSceneY());
            marquee.setX(Math.min(start[0], point.getX()));
            marquee.setY(Math.min(start[1], point.getY()));
            marquee.setWidth(Math.abs(point.getX() - start[0]));
            marquee.setHeight(Math.abs(point.getY() - start[1]));
            e.consume();
        });
        setOnMouseReleased(e -> {
            if (!getChildren().remove(marquee)) return;
            Set<String> names = e.isShiftDown() ? new LinkedHashSet<>(selectedStates) : new LinkedHashSet<>();
            if (marquee.getWidth() > 0 && marquee.getHeight() > 0) {
                for (Node node : getChildren()) {
                    Object name = node.getProperties().get("state-name");
                    if (name instanceof String stateName && marquee.getBoundsInParent().intersects(
                            node.getLayoutX(), node.getLayoutY(), NODE_WIDTH, NODE_HEIGHT)) {
                        names.add(stateName);
                    }
                }
            }
            selectStates.accept(names);
            e.consume();
        });
        setOnContextMenuRequested(e -> {
            if (e.getTarget() != this) return;
            ContextMenu menu = machineMenu.get();
            if (menu != null) menu.show(this, e.getScreenX(), e.getScreenY());
            e.consume();
        });
    }

    void configureViewport(ScrollPane scroll) {
        viewport = scroll;
        InvalidationListener update = obs -> updateGrid(scroll);
        scroll.viewportBoundsProperty().addListener(update);
        scroll.hvalueProperty().addListener(update);
        scroll.vvalueProperty().addListener(update);
        widthProperty().addListener(update);
        heightProperty().addListener(update);
        updateGrid(scroll);
    }

    private void updateGrid(ScrollPane scroll) {
        double width = scroll.getViewportBounds().getWidth();
        double height = scroll.getViewportBounds().getHeight();
        // Keep the grid inside the visible viewport even when graph coordinates are very large.
        double x = Math.max(0, getWidth() - width) * (scroll.getHvalue() - scroll.getHmin())
                / (scroll.getHmax() - scroll.getHmin());
        double y = Math.max(0, getHeight() - height) * (scroll.getVvalue() - scroll.getVmin())
                / (scroll.getVmax() - scroll.getVmin());
        grid.setLayoutX(x);
        grid.setLayoutY(y);
        grid.update(width, height, new Vec2(offsetX - x, offsetY - y), 1);
    }

    void render(StateMachine machine, Set<String> selectedStates, int selectedTransition) {
        getChildren().setAll(grid);
        if (machine == null) {
            offsetX = 0;
            offsetY = 0;
            this.selectedStates = Set.of();
            this.selectedTransition = -1;
            if (viewport != null) updateGrid(viewport);
            setMinSize(800, 600);
            return;
        }
        offsetX = 30 - Math.min(0, machine.states().stream().mapToDouble(StateMachine.State::x).min().orElse(0));
        long loops = machine.transitions().stream().filter(t -> t.source().equals(t.target())).count();
        offsetY = 100 + loops * 35 - Math.min(0,
                machine.states().stream().mapToDouble(StateMachine.State::y).min().orElse(0));
        if (viewport != null) updateGrid(viewport);
        double width = machine.states().stream().mapToDouble(StateMachine.State::x).max().orElse(0) + offsetX + 250;
        double height = machine.states().stream().mapToDouble(StateMachine.State::y).max().orElse(0) + offsetY + 200;
        setMinSize(Math.max(800, width), Math.max(600, height));
        for (int i = 0; i < machine.transitions().size(); i++) {
            getChildren().add(edge(machine, i));
        }
        for (StateMachine.State state : machine.states()) {
            getChildren().add(stateNode(machine, state));
        }
        select(selectedStates, selectedTransition);
    }

    void select(Set<String> selectedStates, int selectedTransition) {
        this.selectedStates = Set.copyOf(selectedStates);
        this.selectedTransition = selectedTransition;
        for (Node node : getChildren()) {
            Object name = node.getProperties().get("state-name");
            if (name != null) {
                node.pseudoClassStateChanged(SELECTED, selectedStates.contains(name));
            }
            Object edge = node.getProperties().get("edge-index");
            if (edge != null) {
                node.pseudoClassStateChanged(SELECTED, Objects.equals(edge, selectedTransition));
            }
        }
    }

    private Node stateNode(StateMachine machine, StateMachine.State state) {
        boolean isInitial = state.name().equals(machine.initialState());
        Label title = new Label((isInitial ? "▶ " : "") + state.name());
        title.getStyleClass().add("state-machine-node-title");
        Label detail = new Label("Marker: " + state.marker());
        detail.getStyleClass().add("state-machine-node-detail");
        title.setMouseTransparent(true);
        detail.setMouseTransparent(true);
        CheckBox loop = new CheckBox("Loop");
        loop.getStyleClass().add("state-machine-loop");
        loop.setSelected(state.loop());
        loop.setOnAction(e -> {
            if (!changeLoop.test(state.name(), loop.isSelected())) loop.setSelected(state.loop());
        });
        VBox content = new VBox(3, title, detail, loop);
        Circle connector = new Circle(7);
        connector.setId("sm-connect-" + state.name());
        connector.getStyleClass().add("state-machine-connector");
        Tooltip.install(connector, new Tooltip("Drag to another state to add a transition"));
        StackPane node = new StackPane(content, connector);
        StackPane.setAlignment(connector, Pos.CENTER_RIGHT);
        node.setId("sm-node-" + state.name());
        node.getProperties().put("state-name", state.name());
        node.getStyleClass().add("state-machine-node");
        if (isInitial) node.getStyleClass().add("initial");
        node.setMinSize(NODE_WIDTH, NODE_HEIGHT);
        node.setPrefSize(NODE_WIDTH, NODE_HEIGHT);
        node.setMaxSize(NODE_WIDTH, NODE_HEIGHT);
        node.relocate(state.x() + offsetX, state.y() + offsetY);
        Line preview = new Line();
        preview.setId("sm-transition-preview");
        preview.getStyleClass().add("state-machine-transition-preview");
        preview.setMouseTransparent(true);
        double[] connectionStart = new double[2];
        connector.setOnMousePressed(e -> {
            if (e.getButton() != MouseButton.PRIMARY) {
                e.consume();
                return;
            }
            requestFocus();
            selectState.accept(state.name(), false);
            connectionStart[0] = e.getSceneX();
            connectionStart[1] = e.getSceneY();
            Point2D start = sceneToLocal(connector.localToScene(0, 0));
            preview.setStartX(start.getX());
            preview.setStartY(start.getY());
            preview.setEndX(start.getX());
            preview.setEndY(start.getY());
            getChildren().add(preview);
            e.consume();
        });
        connector.setOnMouseDragged(e -> {
            Point2D point = sceneToLocal(e.getSceneX(), e.getSceneY());
            preview.setEndX(point.getX());
            preview.setEndY(point.getY());
            e.consume();
        });
        connector.setOnMouseReleased(e -> {
            boolean dragging = getChildren().remove(preview);
            if (dragging && node.getParent() == this
                    && Math.hypot(e.getSceneX() - connectionStart[0], e.getSceneY() - connectionStart[1]) >= 4) {
                Point2D point = sceneToLocal(e.getSceneX(), e.getSceneY());
                getChildren().reversed().stream().filter(n -> n.getProperties().containsKey("state-name"))
                        .filter(n -> n.getBoundsInParent().contains(point))
                        .findFirst().ifPresent(n -> createTransition.accept(state.name(),
                                (String) n.getProperties().get("state-name")));
            }
            e.consume();
        });
        double[] drag = new double[2];
        Map<String, Point2D> origins = new LinkedHashMap<>();
        boolean[] moved = {false};
        node.setOnMousePressed(e -> {
            if (inside(e.getTarget(), loop)) return;
            if (e.getButton() != MouseButton.PRIMARY) return;
            requestFocus();
            selectState.accept(state.name(), e.isShiftDown());
            drag[0] = e.getSceneX();
            drag[1] = e.getSceneY();
            origins.clear();
            moved[0] = false;
            if (selectedStates.contains(state.name())) {
                for (Node item : getChildren()) {
                    Object name = item.getProperties().get("state-name");
                    if (name instanceof String stateName && selectedStates.contains(stateName)) {
                        origins.put(stateName, new Point2D(item.getLayoutX(), item.getLayoutY()));
                    }
                }
            }
            e.consume();
        });
        node.setOnMouseDragged(e -> {
            if (inside(e.getTarget(), loop)) return;
            if (origins.isEmpty() || node.getParent() != this) return;
            double dx = e.getSceneX() - drag[0];
            double dy = e.getSceneY() - drag[1];
            double minX = origins.values().stream().mapToDouble(Point2D::getX).min().orElse(0);
            double minY = origins.values().stream().mapToDouble(Point2D::getY).min().orElse(0);
            Point2D lead = origins.get(state.name());
            dx = snapDelta(lead.getX() - offsetX, dx, minX, e.isControlDown());
            dy = snapDelta(lead.getY() - offsetY, dy, minY, e.isControlDown());
            for (Node item : getChildren()) {
                Point2D origin = origins.get(item.getProperties().get("state-name"));
                if (origin != null) item.relocate(origin.getX() + dx, origin.getY() + dy);
            }
            moved[0] = dx != 0 || dy != 0;
            double finalDx = dx;
            double finalDy = dy;
            var states = machine.states().stream().map(s -> {
                Point2D origin = origins.get(s.name());
                return origin == null ? s : new StateMachine.State(s.name(), s.marker(), s.loop(),
                        origin.getX() + finalDx - offsetX, origin.getY() + finalDy - offsetY);
            }).toList();
            redrawEdges(new StateMachine(machine.name(), machine.initialState(), states, machine.transitions()));
            e.consume();
        });
        node.setOnMouseReleased(e -> {
            if (inside(e.getTarget(), loop)) return;
            if (moved[0] && node.getParent() == this) {
                Map<String, Point2D> positions = new LinkedHashMap<>();
                for (Node item : getChildren()) {
                    Object name = item.getProperties().get("state-name");
                    if (name instanceof String stateName && origins.containsKey(stateName)) {
                        positions.put(stateName, new Point2D(item.getLayoutX() - offsetX, item.getLayoutY() - offsetY));
                    }
                }
                moveStates.accept(positions);
            }
            origins.clear();
            e.consume();
        });
        node.setOnContextMenuRequested(e -> {
            requestFocus();
            selectState.accept(state.name(), false);
            stateMenu.apply(state.name()).show(node, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        return node;
    }

    private static double snapDelta(double lead, double delta, double minimum, boolean snapOff) {
        delta = Math.max(-minimum, delta);
        if (snapOff) return delta;
        double step = CanvasGrid.step(1);
        double snapped = Math.round((lead + delta) / step) * step - lead;
        return snapped < -minimum ? Math.ceil((lead - minimum) / step) * step - lead : snapped;
    }

    private static boolean inside(Object target, Node ancestor) {
        if (!(target instanceof Node node)) return false;
        while (node != null) {
            if (node == ancestor) return true;
            node = node.getParent();
        }
        return false;
    }

    private void redrawEdges(StateMachine machine) {
        getChildren().removeIf(node -> node.getProperties().containsKey("edge-index"));
        for (int i = 0; i < machine.transitions().size(); i++) {
            Node edge = edge(machine, i);
            edge.pseudoClassStateChanged(SELECTED, i == selectedTransition);
            getChildren().add(i + 1, edge);
        }
    }

    private Node edge(StateMachine machine, int index) {
        StateMachine.Transition transition = machine.transitions().get(index);
        StateMachine.State source = machine.states().stream().filter(s -> s.name().equals(transition.source()))
                .findFirst().orElseThrow();
        StateMachine.State destination = machine.states().stream().filter(s -> s.name().equals(transition.target()))
                .findFirst().orElseThrow();
        double sx = source.x() + offsetX + NODE_WIDTH / 2;
        double sy = source.y() + offsetY + NODE_HEIGHT / 2;
        double tx = destination.x() + offsetX + NODE_WIDTH / 2;
        double ty = destination.y() + offsetY + NODE_HEIGHT / 2;
        Group group = new Group();
        group.setId("sm-edge-" + index);
        group.getProperties().put("edge-index", index);
        group.getStyleClass().add("state-machine-edge");
        Text label = new Text(transition.event() == null ? "finished" : transition.event());
        label.getStyleClass().add("state-machine-edge-label");
        if (source.name().equals(destination.name())) {
            long earlier = machine.transitions().subList(0, index).stream()
                    .filter(t -> t.source().equals(source.name()) && t.target().equals(source.name())).count();
            double rise = 100 + earlier * 35;
            CubicCurve curve = new CubicCurve(sx - 30, sy - NODE_HEIGHT / 2, sx - 80, sy - rise,
                    sx + 80, sy - rise, sx + 30, sy - NODE_HEIGHT / 2);
            curve.getStyleClass().add("state-machine-edge-line");
            positionLabel(label, (curve.getStartX() + 3 * curve.getControlX1()
                            + 3 * curve.getControlX2() + curve.getEndX()) / 8,
                    (curve.getStartY() + 3 * curve.getControlY1()
                            + 3 * curve.getControlY2() + curve.getEndY()) / 8,
                    curve.getEndX() - curve.getStartX(), 0);
            group.getChildren().addAll(curve, arrow(curve.getEndX(), curve.getEndY(),
                    curve.getEndX() - curve.getControlX2(), curve.getEndY() - curve.getControlY2()), label);
        } else {
            Point2D direction = new Point2D(tx - sx, ty - sy);
            if (direction.magnitude() < 0.001) direction = new Point2D(1, 0);
            direction = direction.normalize();
            long count = machine.transitions().stream().filter(t -> samePair(t, transition)).count();
            long rank = machine.transitions().subList(0, index).stream().filter(t -> samePair(t, transition)).count();
            double bend = (rank - (count - 1) / 2.0) * 80;
            if (source.name().compareTo(destination.name()) > 0) bend = -bend;
            double controlX = (sx + tx) / 2 - direction.getY() * bend;
            double controlY = (sy + ty) / 2 + direction.getX() * bend;
            Point2D from = cardEdge(sx, sy, controlX - sx, controlY - sy);
            Point2D to = cardEdge(tx, ty, controlX - tx, controlY - ty);
            double fromX = from.getX();
            double fromY = from.getY();
            double toX = to.getX();
            double toY = to.getY();
            QuadCurve curve = new QuadCurve(fromX, fromY, controlX, controlY, toX, toY);
            curve.getStyleClass().add("state-machine-edge-line");
            positionLabel(label, (fromX + 2 * controlX + toX) / 4,
                    (fromY + 2 * controlY + toY) / 4, toX - fromX, toY - fromY);
            group.getChildren().addAll(curve, arrow(toX, toY, toX - controlX, toY - controlY), label);
        }
        group.setOnMouseClicked(e -> {
            requestFocus();
            selectTransition.accept(index);
            e.consume();
        });
        group.setOnContextMenuRequested(e -> {
            requestFocus();
            selectTransition.accept(index);
            transitionMenu.apply(index).show(group, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        return group;
    }

    private static void positionLabel(Text label, double x, double y, double dx, double dy) {
        Point2D normal = new Point2D(dy, -dx);
        if (normal.magnitude() < 0.001) normal = new Point2D(0, -1);
        normal = normal.normalize();
        if (normal.getY() > 0 || (normal.getY() == 0 && normal.getX() < 0)) normal = normal.multiply(-1);
        Point2D side = normal;
        Runnable place = () -> {
            label.setX(0);
            label.setY(0);
            var bounds = label.getLayoutBounds();
            double distance = 8 + Math.abs(side.getX()) * bounds.getWidth() / 2
                    + Math.abs(side.getY()) * bounds.getHeight() / 2;
            label.setX(x + side.getX() * distance - bounds.getCenterX());
            label.setY(y + side.getY() * distance - bounds.getCenterY());
        };
        label.fontProperty().addListener(obs -> place.run());
        place.run();
    }

    private static Point2D cardEdge(double x, double y, double dx, double dy) {
        if (dx == 0 && dy == 0) dx = 1;
        double scale = Math.min(dx == 0 ? Double.POSITIVE_INFINITY : NODE_WIDTH / 2 / Math.abs(dx),
                dy == 0 ? Double.POSITIVE_INFINITY : NODE_HEIGHT / 2 / Math.abs(dy));
        return new Point2D(x + dx * scale, y + dy * scale);
    }

    private static boolean samePair(StateMachine.Transition a, StateMachine.Transition b) {
        return (a.source().equals(b.source()) && a.target().equals(b.target()))
                || (a.source().equals(b.target()) && a.target().equals(b.source()));
    }

    private Polygon arrow(double x, double y, double dx, double dy) {
        Point2D unit = new Point2D(dx, dy).normalize();
        double bx = x - unit.getX() * 10;
        double by = y - unit.getY() * 10;
        Polygon arrow = new Polygon(x, y, bx - unit.getY() * 5, by + unit.getX() * 5,
                bx + unit.getY() * 5, by - unit.getX() * 5);
        arrow.getStyleClass().add("state-machine-edge-arrow");
        return arrow;
    }
}
