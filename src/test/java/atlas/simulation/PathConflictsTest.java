package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.LaneUse;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import atlas.simulation.PathConflicts.Conflict;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Which movements get in each other's way because of their lanes. */
class PathConflictsTest {
    private static final RoadLayout STANDARD = RoadPreset.STANDARD_URBAN.layout();

    private static List<Movement> from(RoadLayout road, Approach approach) {
        return RoadScenario.movements(road).stream()
                .filter(movement -> movement.approach() == approach).toList();
    }

    /** On presets the lanes add nothing to what the movements say themselves. */
    @ParameterizedTest
    @EnumSource(RoadPreset.class)
    void presetsHaveOnlyTheConflictsOfTheirMovements(RoadPreset preset) {
        var conflicts = new PathConflicts(preset.layout());
        List<Movement> all = RoadScenario.movements(preset.layout());
        for (Movement a : all)
            for (Movement b : all)
                if (!a.equals(b)) assertEquals(!a.compatibleWith(b),
                        !conflicts.among(List.of(a, b)).isEmpty(), a + " and " + b);
    }

    /** The narrowest lanes and tightest corners, with any lanes on the arms that the traffic leads to. */
    @Test void theUsualTurnsOfAnArmNeverConflict() {
        for (int in = 1; in <= 4; in++)
            for (int left = 1; left <= 4; left++)
                for (int opposite = 1; opposite <= 4; opposite++)
                    for (int right = 1; right <= 4; right++) {
                        if (in == 4 && opposite == 1) continue; // has no usual turns without a problem
                        RoadLayout road = RoadPreset.RESIDENTIAL.layout()
                                .withLaneWidth(RoadLayout.MIN_LANE_WIDTH)
                                .withCornerRadius(RoadLayout.MIN_CORNER_RADIUS)
                                .withLaneCounts(Approach.EAST, 1, left)
                                .withLaneCounts(Approach.SOUTH, 1, opposite)
                                .withLaneCounts(Approach.WEST, 1, right)
                                .withLaneCounts(Approach.NORTH, in, 1)
                                .withDefaultConnections(Approach.NORTH);
                        assertEquals(List.of(), new PathConflicts(road).among(from(road, Approach.NORTH)),
                                in + " inbound, exits " + left + ", " + opposite + ", " + right);
                    }
    }

    @Test void aMovementConflictsWithItselfIfItsOwnLanesComeTooClose() {
        // Both lanes start 2.75 m apart and shift sideways by two lanes over a short distance.
        RoadLayout road = STANDARD.withLaneWidth(RoadLayout.MIN_LANE_WIDTH)
                .withCornerRadius(RoadLayout.MIN_CORNER_RADIUS)
                .withLaneCounts(Approach.EAST, 1, 1).withLaneCounts(Approach.WEST, 1, 1)
                .withLaneCounts(Approach.SOUTH, 1, 4)
                .withLaneUse(Approach.NORTH, 0, LaneUse.CLOSED.with(Turn.STRAIGHT, 2))
                .withLaneUse(Approach.NORTH, 1, LaneUse.CLOSED.with(Turn.STRAIGHT, 3));
        Movement straight = new Movement(Approach.NORTH, Turn.STRAIGHT);
        assertEquals(List.of(new Conflict(straight, straight)),
                new PathConflicts(road).among(List.of(straight)));
    }
}
