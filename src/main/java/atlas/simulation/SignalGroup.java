package atlas.simulation;

import atlas.road.Movement;
import java.util.List;

/**
 * The movements that one phase releases together. None of them conflict, so every turn in a group is a
 * protected one.
 *
 * @param label short name of the phase, unique within a plan
 * @param description who may go, in words
 */
public record SignalGroup(String label, String description, List<Movement> movements) {
    public SignalGroup {
        movements = List.copyOf(movements);
        if (movements.isEmpty()) throw new IllegalArgumentException("No movements in " + label);
        for (Movement a : movements)
            for (Movement b : movements)
                if (!a.compatibleWith(b))
                    throw new IllegalArgumentException(label + " releases conflicting " + a + " and " + b);
    }

    public boolean serves(Movement movement) {
        return movements.contains(movement);
    }
}
