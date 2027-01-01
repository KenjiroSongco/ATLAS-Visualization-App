package atlas.simulation;

import atlas.road.Approach;
import atlas.road.LaneUse;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * A physical inbound lane together with a phase that releases at least one of its turns. A shared lane
 * whose turns have different phases belongs to each of them.
 *
 * @param lane counting from 0 at the centre line
 */
public record PhaseLane(SignalGroup phase, Approach approach, int lane) {
    /** Each lane once for every phase that serves it, in the order of the phases. */
    static List<PhaseLane> of(RoadLayout road, List<SignalGroup> phases) {
        List<PhaseLane> lanes = new ArrayList<>();
        for (SignalGroup phase : phases)
            for (Approach approach : Approach.values()) {
                List<LaneUse> inbound = road.arm(approach).inbound();
                for (int lane = 0; lane < inbound.size(); lane++)
                    if (inbound.get(lane).targets().keySet().stream()
                            .anyMatch(turn -> phase.serves(new Movement(approach, turn))))
                        lanes.add(new PhaseLane(phase, approach, lane));
            }
        return List.copyOf(lanes);
    }

    /** For display, such as "NS thru, North lane 1". */
    public String label() {
        return phase.label() + ", " + RoadNames.of(approach) + " lane " + (lane + 1);
    }
}
