package atlas.simulation;

import atlas.road.ConnectionPath;
import atlas.road.Movement;
import atlas.road.RoadGeometry;
import atlas.road.RoadLayout;
import atlas.road.Turn;
import java.util.ArrayList;
import java.util.List;

/**
 * Tells which movements of a road cannot be released together. Besides those that cross by nature, these
 * are the ones whose paths come too close because of the lanes that they lead to.
 */
final class PathConflicts {
    /**
     * The least distance in metres between the paths of neighbouring lanes. The widest car of the
     * simulation is 1.86 m. The default connections of any road keep at least this distance.
     */
    static final double SAME_ARM_GAP = 2.1;
    /** The least distance between oncoming left turns, which leaves room for a wide vehicle. */
    static final double ONCOMING_GAP = 2.7;

    /** Two movements that conflict, or the same one twice if its own lanes do. */
    record Conflict(Movement first, Movement second) {}

    private final List<ConnectionPath> paths;

    PathConflicts(RoadLayout road) {
        paths = new RoadGeometry(road).paths();
    }

    /** All conflicts between movements that are released together. */
    List<Conflict> among(List<Movement> movements) {
        List<Conflict> conflicts = new ArrayList<>();
        for (int i = 0; i < movements.size(); i++)
            for (int j = i; j < movements.size(); j++)
                if (between(movements.get(i), movements.get(j)))
                    conflicts.add(new Conflict(movements.get(i), movements.get(j)));
        return conflicts;
    }

    private boolean between(Movement a, Movement b) {
        if (!a.compatibleWith(b)) return true;
        boolean sameArm = a.approach() == b.approach();
        // Oncoming traffic that does not turn left stays on its own side of the centre line.
        if (!sameArm && a.turn() != Turn.LEFT) return false;
        double gap = sameArm ? SAME_ARM_GAP : ONCOMING_GAP;
        for (ConnectionPath first : pathsOf(a))
            for (ConnectionPath second : pathsOf(b)) {
                // Vehicles in one lane follow each other, and further lanes have another one in between.
                if (sameArm && Math.abs(first.connection().lane() - second.connection().lane()) != 1) continue;
                if (first.closestDistance(second) < gap) return true;
            }
        return false;
    }

    private List<ConnectionPath> pathsOf(Movement movement) {
        return paths.stream().filter(path -> path.connection().movement().equals(movement)).toList();
    }
}
