package atlas.simulation;

import atlas.road.Movement;
import java.util.List;

/** A phase that has not been checked. Unlike a {@link SignalGroup} it may be empty or have conflicts. */
record PhaseDraft(String label, String description, List<Movement> movements) {
    PhaseDraft {
        movements = List.copyOf(movements);
    }

    static PhaseDraft of(SignalGroup group) {
        return new PhaseDraft(group.label(), group.description(), group.movements());
    }

    SignalGroup group() {
        return new SignalGroup(label, description, movements);
    }
}
