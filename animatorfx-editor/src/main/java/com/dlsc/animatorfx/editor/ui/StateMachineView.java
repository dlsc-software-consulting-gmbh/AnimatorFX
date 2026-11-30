package com.dlsc.animatorfx.editor.ui;

import com.dlsc.animatorfx.editor.doc.Commands;
import com.dlsc.animatorfx.editor.doc.EditorDocument;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.Marker;
import com.dlsc.animatorfx.model.StateMachine;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2AL;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * An editable graph of a document's marker-based state machines. Each completed edit is a
 * document command, so the normal document undo and recovery mechanisms apply.
 */
public final class StateMachineView extends BorderPane {

    private final ObjectProperty<EditorDocument> document = new SimpleObjectProperty<>(this, "document");
    private final ChangeListener<Animation> animationListener = (obs, before, after) -> refresh();
    private final ComboBox<String> machines = combo("sm-machines");
    private final Label message = new Label();
    private final StateMachineGraph graph = new StateMachineGraph(this::selectState, this::selectTransition,
            this::selectStates, this::moveStates, this::promptTransition, this::deleteSelection,
            this::changeLoop, this::stateMenu, this::transitionMenu, this::machineMenu);
    private final VBox transitionPrompt = new VBox(8);
    private final Label transitionHeading = new Label();
    private final TextField newTransitionEvent = field("sm-new-transition-event");
    private final Label transitionError = new Label();
    private final VBox editPrompt = new VBox(8);
    private final Label editHeading = new Label();
    private final TextField editValue = field("sm-edit-value");
    private final Label editError = new Label();
    private final Button editConfirm = button("sm-edit-confirm", "Save");
    private final Button addState = button("sm-add-state", "Add State");
    private final Button deleteMachine = button("sm-delete-machine", "Delete Machine");
    private String selectedMachine;
    private String selectedState;
    private final Set<String> selectedStates = new LinkedHashSet<>();
    private int selectedTransition = -1;
    private boolean refreshing;
    private EditorDocument pendingDocument;
    private StateMachine pendingMachine;
    private String pendingSource;
    private String pendingTarget;

    public StateMachineView() {
        setId("state-machine-view");
        setFocusTraversable(true);
        getStyleClass().add("state-machine-view");
        Button create = button("sm-create-machine", "New Machine");
        create.setGraphic(new FontIcon(Material2AL.ADD));
        deleteMachine.setGraphic(new FontIcon(Material2AL.DELETE_OUTLINE));
        addState.setGraphic(new FontIcon(Material2AL.ADD));
        create.getStyleClass().addAll("icon-button", "pill");
        deleteMachine.getStyleClass().addAll("icon-button", "pill");
        addState.getStyleClass().addAll("icon-button", "pill");
        machines.setPrefWidth(180);
        FlowPane toolbar = new FlowPane(8, 6, new Label("Machine"), machines, create, deleteMachine, addState);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPrefWrapLength(620);
        toolbar.setMaxWidth(620);
        toolbar.setMaxHeight(Region.USE_PREF_SIZE);
        toolbar.getStyleClass().add("state-machine-toolbar");

        ScrollPane graphScroll = new ScrollPane(graph);
        graphScroll.setId("sm-graph-scroll");
        graphScroll.setPannable(false);
        graphScroll.getStyleClass().add("state-machine-graph-scroll");
        graphScroll.setFitToWidth(true);
        graphScroll.setFitToHeight(true);
        graph.configureViewport(graphScroll);
        Button confirm = button("sm-transition-confirm", "Add Transition");
        Button cancel = button("sm-transition-cancel", "Cancel");
        confirm.setOnAction(e -> confirmTransition());
        cancel.setOnAction(e -> hideTransitionPrompt());
        newTransitionEvent.setPromptText("Empty = playback finishes");
        newTransitionEvent.setOnAction(e -> confirmTransition());
        transitionError.setId("sm-transition-error");
        transitionError.setWrapText(true);
        transitionError.getStyleClass().add("state-machine-message");
        transitionPrompt.setId("sm-transition-prompt");
        transitionPrompt.getStyleClass().add("state-machine-transition-prompt");
        transitionHeading.getStyleClass().add("state-machine-node-title");
        transitionPrompt.getChildren().addAll(transitionHeading, new Label("Event"), newTransitionEvent, transitionError,
                new HBox(8, confirm, cancel));
        transitionPrompt.setMaxSize(340, Region.USE_PREF_SIZE);
        transitionPrompt.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                hideTransitionPrompt();
                e.consume();
            }
        });
        hideTransitionPrompt();
        Button cancelEdit = button("sm-edit-cancel", "Cancel");
        cancelEdit.setOnAction(e -> hideEditPrompt());
        editHeading.getStyleClass().add("state-machine-node-title");
        editError.getStyleClass().add("state-machine-message");
        editError.setWrapText(true);
        editPrompt.getStyleClass().add("state-machine-transition-prompt");
        editPrompt.getChildren().addAll(editHeading, editValue, editError, new HBox(8, editConfirm, cancelEdit));
        editPrompt.setMaxSize(340, Region.USE_PREF_SIZE);
        editPrompt.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                hideEditPrompt();
                e.consume();
            }
        });
        editValue.setOnAction(e -> editConfirm.fire());
        hideEditPrompt();
        message.setId("sm-message");
        message.setWrapText(true);
        message.setMaxWidth(420);
        message.setMouseTransparent(true);
        message.getStyleClass().addAll("state-machine-message", "state-machine-status");
        StackPane graphArea = new StackPane(graphScroll, toolbar, message, transitionPrompt, editPrompt);
        BorderPane.setMargin(graphArea, new Insets(12));
        StackPane.setAlignment(toolbar, Pos.TOP_LEFT);
        StackPane.setMargin(toolbar, new Insets(12));
        StackPane.setAlignment(message, Pos.BOTTOM_LEFT);
        StackPane.setMargin(message, new Insets(12));
        setCenter(graphArea);

        document.addListener((obs, before, after) -> {
            if (before != null) before.animationProperty().removeListener(animationListener);
            if (after != null) after.animationProperty().addListener(animationListener);
            selectedMachine = null;
            selectedState = null;
            selectedStates.clear();
            selectedTransition = -1;
            refresh();
        });
        machines.setOnAction(e -> {
            if (!refreshing) {
                selectedMachine = machines.getValue();
                StateMachine selected = machine();
                selectedState = selected == null ? null : selected.initialState();
                selectedStates.clear();
                selectedTransition = -1;
                refresh();
            }
        });
        create.setOnAction(e -> createMachine());
        deleteMachine.setOnAction(e -> deleteMachine());
        addState.setOnAction(e -> addState());
        refresh();
    }

    /**
     * The document whose machines are edited.
     *
     * @return the document property
     */
    public final ObjectProperty<EditorDocument> documentProperty() {
        return document;
    }

    public final EditorDocument getDocument() {
        return document.get();
    }

    public final void setDocument(EditorDocument value) {
        document.set(value);
    }

    private static ComboBox<String> combo(String id) {
        ComboBox<String> combo = new ComboBox<>();
        combo.setId(id);
        combo.getStyleClass().add("compact-combo");
        combo.setMaxWidth(Double.MAX_VALUE);
        return combo;
    }

    private static TextField field(String id) {
        TextField field = new TextField();
        field.setId(id);
        field.getStyleClass().add("text-value-field");
        return field;
    }

    private static Button button(String id, String text) {
        Button button = new Button(text);
        button.setId(id);
        return button;
    }

    private StateMachine machine() {
        EditorDocument doc = getDocument();
        return doc == null ? null : doc.getAnimation().stateMachines().stream()
                .filter(m -> m.name().equals(selectedMachine)).findFirst().orElse(null);
    }

    private StateMachine.State state(StateMachine machine) {
        return machine == null ? null : machine.states().stream()
                .filter(s -> s.name().equals(selectedState)).findFirst().orElse(null);
    }

    private void refresh() {
        hideTransitionPrompt();
        hideEditPrompt();
        refreshing = true;
        try {
            EditorDocument doc = getDocument();
            List<StateMachine> all = doc == null ? List.of() : doc.getAnimation().stateMachines();
            machines.getItems().setAll(all.stream().map(StateMachine::name).toList());
            if (!machines.getItems().contains(selectedMachine)) {
                selectedMachine = all.isEmpty() ? null : all.getFirst().name();
                selectedState = all.isEmpty() ? null : all.getFirst().initialState();
                selectedStates.clear();
                selectedTransition = -1;
            }
            machines.setValue(selectedMachine);
            StateMachine machine = machine();
            if (machine != null && selectedState != null && state(machine) == null) {
                selectedState = machine.initialState();
                selectedStates.clear();
                selectedTransition = -1;
            }
            if (machine == null) {
                selectedStates.clear();
            } else {
                Set<String> names = new LinkedHashSet<>(machine.states().stream().map(StateMachine.State::name).toList());
                selectedStates.retainAll(names);
                if (selectedStates.isEmpty() && selectedState != null && selectedTransition < 0) {
                    selectedStates.add(selectedState);
                }
            }
            if (machine == null || selectedTransition >= machine.transitions().size()) {
                selectedTransition = -1;
            }
            machines.setDisable(doc == null || all.isEmpty());
            deleteMachine.setDisable(machine == null);
            addState.setDisable(machine == null);
            graph.render(machine, selectedStates, selectedTransition);
            showValidation(machine);
        } finally {
            refreshing = false;
        }
    }

    private void showValidation(StateMachine machine) {
        if (getDocument() == null) {
            message.setText("Open a document to edit state machines.");
        } else if (machine == null) {
            message.setText("Create a marker on the timeline, then add a state machine.");
        } else {
            try {
                machine.validateMarkers(getDocument().getAnimation());
                message.setText("Drag states to arrange them; drag a connection handle to add a transition.");
            } catch (IllegalArgumentException ex) {
                message.setText(ex.getMessage());
            }
        }
    }

    private void selectState(String name, boolean toggle) {
        if (toggle) {
            if (!selectedStates.remove(name)) selectedStates.add(name);
        } else if (!selectedStates.contains(name) || selectedTransition >= 0) {
            selectedStates.clear();
            selectedStates.add(name);
        }
        selectedState = selectedStates.contains(name) ? name : selectedStates.stream().findFirst().orElse(null);
        selectedTransition = -1;
        graph.select(selectedStates, selectedTransition);
    }

    private void selectStates(Set<String> names) {
        selectedStates.clear();
        selectedStates.addAll(names);
        selectedState = selectedStates.stream().findFirst().orElse(null);
        selectedTransition = -1;
        graph.select(selectedStates, selectedTransition);
    }

    private void selectTransition(int index) {
        StateMachine machine = machine();
        if (machine != null && index >= 0 && index < machine.transitions().size()) {
            selectedTransition = index;
            selectedState = machine.transitions().get(index).source();
            selectedStates.clear();
            graph.select(selectedStates, selectedTransition);
        }
    }

    private void createMachine() {
        EditorDocument doc = getDocument();
        if (doc == null) return;
        if (doc.getAnimation().markers().isEmpty()) {
            message.setText("Create a marker before adding a state machine.");
            return;
        }
        String name = unique("Machine ", doc.getAnimation().stateMachines().stream().map(StateMachine::name).toList());
        StateMachine machine = new StateMachine(name, "State 1",
                List.of(new StateMachine.State("State 1", doc.getAnimation().markers().getFirst().name(), false, 50, 80)),
                List.of());
        selectedMachine = name;
        selectedState = "State 1";
        selectedStates.clear();
        selectedStates.add(selectedState);
        selectedTransition = -1;
        doc.execute(Commands.setDocument("Add State Machine", animation -> {
            List<StateMachine> all = new ArrayList<>(animation.stateMachines());
            all.add(machine);
            return animation.withStateMachines(all);
        }));
    }

    private ContextMenu machineMenu() {
        StateMachine current = machine();
        if (current == null) return null;
        MenuItem rename = new MenuItem("Rename Machine...");
        rename.setOnAction(e -> promptEdit("Rename Machine", current.name(), value -> {
            String name = value.strip();
            if (!name.equals(current.name()) && getDocument().getAnimation().stateMachines().stream()
                    .anyMatch(m -> m.name().equals(name))) {
                throw new IllegalArgumentException("Duplicate state machine: " + name);
            }
            StateMachine changed = new StateMachine(name, current.initialState(), current.states(),
                    current.transitions());
            updateMachine("Rename State Machine", current, changed, selectedState, selectedTransition);
        }));
        return new ContextMenu(rename);
    }

    private ContextMenu stateMenu(String name) {
        StateMachine current = machine();
        StateMachine.State selected = current.states().stream().filter(s -> s.name().equals(name))
                .findFirst().orElseThrow();
        MenuItem rename = new MenuItem("Rename State...");
        rename.setOnAction(e -> promptEdit("Rename State", name, value ->
                changeState(name, value.strip(), selected.marker(), selected.loop(), false)));
        Menu markers = new Menu("Marker");
        for (Marker marker : getDocument().getAnimation().markers()) {
            MenuItem item = new MenuItem(marker.name());
            item.setOnAction(e -> tryEdit(() ->
                    changeState(name, name, marker.name(), selected.loop(), false)));
            markers.getItems().add(item);
        }
        markers.setDisable(markers.getItems().isEmpty());
        MenuItem initial = new MenuItem("Set Initial State");
        initial.setDisable(name.equals(current.initialState()));
        initial.setOnAction(e -> tryEdit(() ->
                changeState(name, name, selected.marker(), selected.loop(), true)));
        MenuItem delete = new MenuItem("Delete State");
        delete.setOnAction(e -> deleteSelection());
        return new ContextMenu(rename, markers, initial, delete);
    }

    private ContextMenu transitionMenu(int index) {
        StateMachine current = machine();
        StateMachine.Transition transition = current.transitions().get(index);
        MenuItem edit = new MenuItem("Edit Event...");
        edit.setOnAction(e -> promptEdit("Transition Event (empty = playback finishes)",
                transition.event() == null ? "" : transition.event(), value ->
                        changeTransition(index, transition.target(), value.strip())));
        Menu targets = new Menu("Target");
        for (StateMachine.State state : current.states()) {
            MenuItem item = new MenuItem(state.name());
            item.setOnAction(e -> tryEdit(() ->
                    changeTransition(index, state.name(), transition.event())));
            targets.getItems().add(item);
        }
        MenuItem delete = new MenuItem("Delete Transition");
        delete.setOnAction(e -> deleteSelection());
        return new ContextMenu(edit, targets, delete);
    }

    private void changeTransition(int index, String target, String event) {
        StateMachine current = machine();
        StateMachine.Transition previous = current.transitions().get(index);
        List<StateMachine.Transition> transitions = new ArrayList<>(current.transitions());
        transitions.set(index, new StateMachine.Transition(previous.source(), target,
                event == null || event.isEmpty() ? null : event));
        StateMachine changed = new StateMachine(current.name(), current.initialState(), current.states(), transitions);
        if (!changed.equals(current)) updateMachine("Edit Transition", current, changed, previous.source(), index);
    }

    private boolean changeLoop(String name, boolean loop) {
        StateMachine current = machine();
        if (current == null) return false;
        StateMachine.State selected = current.states().stream().filter(s -> s.name().equals(name))
                .findFirst().orElse(null);
        if (selected == null) return false;
        try {
            changeState(name, name, selected.marker(), loop, false);
            return true;
        } catch (IllegalArgumentException ex) {
            message.setText(ex.getMessage());
            return false;
        }
    }

    private void tryEdit(Runnable edit) {
        try {
            edit.run();
        } catch (IllegalArgumentException ex) {
            message.setText(ex.getMessage());
        }
    }

    private void promptEdit(String title, String value, Consumer<String> edit) {
        EditorDocument document = getDocument();
        StateMachine current = machine();
        hideTransitionPrompt();
        editHeading.setText(title);
        editValue.setText(value);
        editError.setText("");
        editConfirm.setOnAction(e -> {
            if (document != getDocument() || !current.equals(machine())) {
                hideEditPrompt();
                return;
            }
            try {
                edit.accept(editValue.getText());
                hideEditPrompt();
            } catch (IllegalArgumentException ex) {
                editError.setText(ex.getMessage());
            }
        });
        editPrompt.setManaged(true);
        editPrompt.setVisible(true);
        editValue.requestFocus();
        editValue.selectAll();
    }

    private void hideEditPrompt() {
        editPrompt.setVisible(false);
        editPrompt.setManaged(false);
    }

    private void deleteMachine() {
        StateMachine current = machine();
        if (current == null) return;
        getDocument().execute(Commands.setDocument("Delete State Machine", animation ->
                animation.withStateMachines(animation.stateMachines().stream()
                        .filter(m -> !m.name().equals(current.name())).toList())));
    }

    private void addState() {
        StateMachine current = machine();
        if (current == null) return;
        List<Marker> markers = getDocument().getAnimation().markers();
        if (markers.isEmpty()) {
            message.setText("Create a marker before adding a state.");
            return;
        }
        String name = unique("State ", current.states().stream().map(StateMachine.State::name).toList());
        int index = current.states().size();
        List<StateMachine.State> all = new ArrayList<>(current.states());
        all.add(new StateMachine.State(name, markers.getFirst().name(), false,
                50 + (index % 4) * 210, 80 + (index / 4) * 130));
        updateMachine("Add State", current,
                new StateMachine(current.name(), current.initialState(), all, current.transitions()), name, -1);
    }

    private void changeState(String oldName, String name, String marker, boolean loop, boolean initial) {
        StateMachine current = machine();
        StateMachine.State selected = current == null ? null : current.states().stream()
                .filter(s -> s.name().equals(oldName)).findFirst().orElse(null);
        if (selected == null) return;
        StateMachine.State updated = new StateMachine.State(name, marker, loop, selected.x(), selected.y());
        List<StateMachine.State> all = current.states().stream()
                .map(s -> s.name().equals(oldName) ? updated : s).toList();
        List<StateMachine.Transition> transitions = current.transitions().stream()
                .map(t -> new StateMachine.Transition(t.source().equals(oldName) ? name : t.source(),
                        t.target().equals(oldName) ? name : t.target(), t.event())).toList();
        String initialState = initial || current.initialState().equals(oldName) ? name : current.initialState();
        StateMachine changed = new StateMachine(current.name(), initialState, all, transitions);
        if (changed.equals(current)) return;
        if (!oldName.equals(name) && selectedStates.remove(oldName)) {
            selectedStates.add(name);
        }
        String nextState = oldName.equals(selectedState) ? name : selectedState;
        updateMachine("Edit State", current, changed, nextState, selectedTransition, true);
    }

    private void deleteState() {
        StateMachine current = machine();
        if (current == null || selectedStates.isEmpty()) return;
        if (current.states().size() == selectedStates.size()) {
            message.setText("A machine needs a state; delete the machine instead.");
            return;
        }
        List<StateMachine.State> remaining = current.states().stream()
                .filter(s -> !selectedStates.contains(s.name())).toList();
        List<StateMachine.Transition> transitions = current.transitions().stream()
                .filter(t -> !selectedStates.contains(t.source()) && !selectedStates.contains(t.target())).toList();
        String initialState = selectedStates.contains(current.initialState())
                ? remaining.getFirst().name() : current.initialState();
        updateMachine("Delete State", current,
                new StateMachine(current.name(), initialState, remaining, transitions), initialState, -1);
    }

    private void promptTransition(String source, String destination) {
        StateMachine current = machine();
        if (current == null) return;
        pendingDocument = getDocument();
        pendingMachine = current;
        pendingSource = source;
        pendingTarget = destination;
        transitionHeading.setText(source + " → " + destination);
        newTransitionEvent.clear();
        transitionError.setText("");
        transitionPrompt.setManaged(true);
        transitionPrompt.setVisible(true);
        newTransitionEvent.requestFocus();
    }

    private void hideTransitionPrompt() {
        transitionPrompt.setVisible(false);
        transitionPrompt.setManaged(false);
        pendingDocument = null;
        pendingMachine = null;
        pendingSource = null;
        pendingTarget = null;
    }

    private void confirmTransition() {
        if (pendingDocument != getDocument() || pendingMachine == null || !pendingMachine.equals(machine())) {
            hideTransitionPrompt();
            return;
        }
        try {
            String text = newTransitionEvent.getText().strip();
            List<StateMachine.Transition> all = new ArrayList<>(pendingMachine.transitions());
            all.add(new StateMachine.Transition(pendingSource, pendingTarget, text.isEmpty() ? null : text));
            StateMachine updated = new StateMachine(pendingMachine.name(), pendingMachine.initialState(),
                    pendingMachine.states(), all);
            updateMachine("Add Transition", pendingMachine, updated, pendingSource, all.size() - 1);
        } catch (IllegalArgumentException ex) {
            transitionError.setText(ex.getMessage());
        }
    }

    private void deleteTransition() {
        StateMachine current = machine();
        if (current == null || selectedTransition < 0) return;
        List<StateMachine.Transition> all = new ArrayList<>(current.transitions());
        all.remove(selectedTransition);
        updateMachine("Delete Transition", current,
                new StateMachine(current.name(), current.initialState(), current.states(), all), selectedState, -1);
    }

    private void deleteSelection() {
        if (selectedTransition >= 0) deleteTransition();
        else deleteState();
    }

    private void updateMachine(String action, StateMachine previous, StateMachine updated,
                               String nextState, int nextTransition) {
        updateMachine(action, previous, updated, nextState, nextTransition, false);
    }

    private void updateMachine(String action, StateMachine previous, StateMachine updated,
                               String nextState, int nextTransition, boolean preserveSelection) {
        EditorDocument doc = getDocument();
        try {
            // Validate duplicate machine names before changing the selection.
            if (!previous.name().equals(updated.name()) && doc.getAnimation().stateMachines().stream()
                    .anyMatch(m -> m.name().equals(updated.name()))) {
                throw new IllegalArgumentException("Duplicate state machine: " + updated.name());
            }
            selectedMachine = updated.name();
            selectedState = nextState;
            selectedTransition = nextTransition;
            if (!preserveSelection) {
                selectedStates.clear();
                if (nextState != null && nextTransition < 0) selectedStates.add(nextState);
            }
            doc.execute(Commands.setDocument(action, animation -> {
                List<StateMachine> all = new ArrayList<>(animation.stateMachines());
                int index = all.indexOf(previous);
                if (index >= 0) all.set(index, updated);
                return animation.withStateMachines(all);
            }));
            refresh();
        } catch (IllegalArgumentException ex) {
            message.setText(ex.getMessage());
        }
    }

    private static String unique(String prefix, List<String> names) {
        int n = 1;
        while (names.contains(prefix + n)) n++;
        return prefix + n;
    }

    private void moveStates(Map<String, Point2D> positions) {
        StateMachine current = machine();
        if (current == null || positions.isEmpty()) return;
        List<StateMachine.State> moved = current.states().stream()
                .map(s -> {
                    Point2D position = positions.get(s.name());
                    return position == null ? s
                            : new StateMachine.State(s.name(), s.marker(), s.loop(), position.getX(), position.getY());
                }).toList();
        if (moved.equals(current.states())) return;
        updateMachine("Move State", current,
                new StateMachine(current.name(), current.initialState(), moved, current.transitions()),
                selectedState, -1, true);
    }
}
