package atlas.simulation;

import atlas.road.Movement;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Decision O-03: the score of a grouped phase is the number of different waiting vehicles that it could
 * release. In a shared lane nobody can pass, so counting stops at the first vehicle that cannot go.
 * Speeds play no part.
 */
public final class QueueScore {
    /** @param blocked whether it could not go even on green, because its exit is full */
    public record Queued(int id, Movement movement, boolean blocked) {}

    private QueueScore() {}

    /** @param lanes the waiting vehicles of each inbound lane, front to back */
    public static int of(SignalGroup group, List<List<Queued>> lanes) {
        Set<Integer> eligible = new HashSet<>();
        for (List<Queued> lane : lanes)
            for (Queued vehicle : lane) {
                if (vehicle.blocked() || !group.serves(vehicle.movement())) break;
                eligible.add(vehicle.id());
            }
        return eligible.size();
    }
}
