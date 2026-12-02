package com.dlsc.animatorfx.automation;

import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.StateMachine;
import com.dlsc.animatorfx.model.Vec2;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Pure state-machine operations shared by the editor and automation tools. */
public final class StateMachineOperations {

    public static Animation createMachine(Animation animation, StateMachine machine) {
        Objects.requireNonNull(machine, "machine");
        if (animation.stateMachines().stream().anyMatch(existing -> existing.name().equals(machine.name()))) {
            throw new IllegalArgumentException("Duplicate state machine: " + machine.name());
        }
        machine.validateMarkers(animation);
        List<StateMachine> machines = new ArrayList<>(animation.stateMachines());
        machines.add(machine);
        return animation.withStateMachines(machines);
    }

    public static Animation updateMachine(Animation animation, String oldName, StateMachine machine) {
        Objects.requireNonNull(machine, "machine");
        StateMachine old = machine(animation, oldName);
        if (!oldName.equals(machine.name()) && animation.stateMachines().stream()
                .anyMatch(existing -> existing.name().equals(machine.name()))) {
            throw new IllegalArgumentException("Duplicate state machine: " + machine.name());
        }
        machine.validateMarkers(animation);
        List<StateMachine> machines = new ArrayList<>(animation.stateMachines());
        machines.set(machines.indexOf(old), machine);
        return animation.withStateMachines(machines);
    }

    public static Animation deleteMachine(Animation animation, String name) {
        StateMachine machine = machine(animation, name);
        return animation.withStateMachines(animation.stateMachines().stream().filter(item -> item != machine).toList());
    }

    public static Animation createState(Animation animation, String machineName, StateMachine.State state,
                                        boolean initial) {
        StateMachine machine = machine(animation, machineName);
        if (machine.states().stream().anyMatch(existing -> existing.name().equals(state.name()))) {
            throw new IllegalArgumentException("Duplicate state: " + state.name());
        }
        List<StateMachine.State> states = new ArrayList<>(machine.states());
        states.add(state);
        StateMachine updated = new StateMachine(machine.name(), initial ? state.name() : machine.initialState(),
                states, machine.transitions());
        return updateMachine(animation, machineName, updated);
    }

    public static Animation updateState(Animation animation, String machineName, String oldName,
                                        String name, String marker, Boolean loop, Double x, Double y,
                                        Boolean initial, boolean useInitial) {
        StateMachine machine = machine(animation, machineName);
        StateMachine.State old = machine.states().stream().filter(state -> state.name().equals(oldName)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown state"));
        StateMachine.State updated = new StateMachine.State(name == null ? old.name() : name,
                marker == null ? old.marker() : marker, loop == null ? old.loop() : loop,
                x == null ? old.x() : x, y == null ? old.y() : y);
        if (!oldName.equals(updated.name()) && machine.states().stream()
                .anyMatch(state -> state.name().equals(updated.name()))) {
            throw new IllegalArgumentException("Duplicate state: " + updated.name());
        }
        List<StateMachine.State> states = machine.states().stream()
                .map(state -> state.name().equals(oldName) ? updated : state).toList();
        List<StateMachine.Transition> transitions = machine.transitions().stream()
                .map(transition -> new StateMachine.Transition(
                        transition.source().equals(oldName) ? updated.name() : transition.source(),
                        transition.target().equals(oldName) ? updated.name() : transition.target(),
                        transition.event())).toList();
        String initialState = useInitial && Boolean.TRUE.equals(initial) ? updated.name()
                : machine.initialState().equals(oldName) ? updated.name() : machine.initialState();
        return updateMachine(animation, machineName,
                new StateMachine(machine.name(), initialState, states, transitions));
    }

    public static Animation deleteStates(Animation animation, String machineName, Collection<String> stateNames) {
        StateMachine machine = machine(animation, machineName);
        if (stateNames == null || stateNames.isEmpty()
                || stateNames.size() != new HashSet<>(stateNames).size()
                || stateNames.stream().anyMatch(name -> machine.states().stream()
                .noneMatch(state -> state.name().equals(name)))) {
            throw new IllegalArgumentException("Provide existing distinct state names");
        }
        if (stateNames.size() >= machine.states().size()) {
            throw new IllegalArgumentException("A machine needs a state; delete the machine instead");
        }
        List<StateMachine.State> states = machine.states().stream()
                .filter(state -> !stateNames.contains(state.name())).toList();
        List<StateMachine.Transition> transitions = machine.transitions().stream()
                .filter(transition -> !stateNames.contains(transition.source())
                        && !stateNames.contains(transition.target())).toList();
        String initial = stateNames.contains(machine.initialState()) ? states.getFirst().name() : machine.initialState();
        return updateMachine(animation, machineName,
                new StateMachine(machine.name(), initial, states, transitions));
    }

    public static Animation moveStates(Animation animation, String machineName, Map<String, Vec2> positions) {
        StateMachine machine = machine(animation, machineName);
        List<StateMachine.State> states = machine.states().stream().map(state -> {
            Vec2 position = positions.get(state.name());
            return position == null ? state : new StateMachine.State(state.name(), state.marker(),
                    state.loop(), position.x(), position.y());
        }).toList();
        return states.equals(machine.states()) ? animation : updateMachine(animation, machineName,
                new StateMachine(machine.name(), machine.initialState(), states, machine.transitions()));
    }

    public static Animation createTransition(Animation animation, String machineName,
                                             StateMachine.Transition transition) {
        StateMachine machine = machine(animation, machineName);
        List<StateMachine.Transition> transitions = new ArrayList<>(machine.transitions());
        transitions.add(transition);
        return updateMachine(animation, machineName,
                new StateMachine(machine.name(), machine.initialState(), machine.states(), transitions));
    }

    public static Animation updateTransition(Animation animation, String machineName,
                                             StateMachine.Transition previous,
                                             StateMachine.Transition updated) {
        StateMachine machine = machine(animation, machineName);
        int index = machine.transitions().indexOf(previous);
        if (index < 0) throw new IllegalArgumentException("Unknown transition");
        List<StateMachine.Transition> transitions = new ArrayList<>(machine.transitions());
        transitions.set(index, updated);
        return updateMachine(animation, machineName,
                new StateMachine(machine.name(), machine.initialState(), machine.states(), transitions));
    }

    public static Animation deleteTransitions(Animation animation, String machineName,
                                              Collection<StateMachine.Transition> removals) {
        StateMachine machine = machine(animation, machineName);
        if (removals == null || removals.isEmpty()
                || removals.stream().anyMatch(transition -> !machine.transitions().contains(transition))) {
            throw new IllegalArgumentException("Provide existing transitions");
        }
        List<StateMachine.Transition> transitions = machine.transitions().stream()
                .filter(transition -> !removals.contains(transition)).toList();
        return updateMachine(animation, machineName,
                new StateMachine(machine.name(), machine.initialState(), machine.states(), transitions));
    }

    private static StateMachine machine(Animation animation, String name) {
        return animation.stateMachines().stream().filter(item -> item.name().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown state machine"));
    }

    private StateMachineOperations() {
    }
}
