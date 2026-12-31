package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.TimingConfig;
import atlas.road.Approach;
import atlas.road.LaneUse;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A finished scenario cannot be made from parts that do not fit together, whoever makes it. */
class RoadScenarioTest {
    private static final RoadLayout STANDARD = RoadPreset.STANDARD_URBAN.layout();
    private static final List<SignalGroup> GROUPS = AdvancedDemo.GROUPS;

    private static void assertRejected(RoadLayout road, List<SignalGroup> phases, String reason) {
        var error = assertThrows(IllegalArgumentException.class, () -> new RoadScenario(road, phases));
        assertTrue(error.getMessage().contains(reason), error.getMessage());
    }

    private static List<SignalGroup> groupsAnd(SignalGroup extra) {
        List<SignalGroup> phases = new ArrayList<>(GROUPS);
        phases.add(extra);
        return phases;
    }

    @Test void theRoadAndPhasesOfTheAdvancedDemonstrationFit() {
        List<SignalGroup> phases = new ArrayList<>(GROUPS);
        RoadScenario scenario = new RoadScenario(STANDARD, phases);
        phases.clear();
        assertEquals(GROUPS, scenario.phases());
        assertThrows(UnsupportedOperationException.class, () -> scenario.phases().clear());
    }

    @Test void eachMovementIsReleasedExactlyOnce() {
        assertRejected(STANDARD, GROUPS.subList(0, 3), "East left has no phase.");
        assertRejected(STANDARD, groupsAnd(new SignalGroup("Again", "", List.of(
                new Movement(Approach.NORTH, Turn.LEFT)))), "North left is released more than once.");
        assertRejected(STANDARD, groupsAnd(GROUPS.getFirst()), "Two phases are called NS thru.");
        assertRejected(STANDARD, List.of(), "A cycle needs 2 to 6 phases, not 0.");
    }

    @Test void onlyPermittedMovementsAreReleased() {
        RoadLayout road = STANDARD.withLaneUse(Approach.NORTH, 0, LaneUse.CLOSED.with(Turn.STRAIGHT, 0));
        assertRejected(road, GROUPS, "NS left releases North left, which no lane permits.");
    }

    @Test void aRoadWithProblemsIsRejected() {
        RoadLayout road = STANDARD.withLaneCounts(Approach.WEST, 2, 1);
        assertRejected(road, GROUPS, road.problems().getFirst().message());
    }

    @Test void movementsAreListedByArmFromLeftToRight() {
        RoadLayout road = STANDARD.withLaneUse(Approach.NORTH, 0, LaneUse.CLOSED.with(Turn.STRAIGHT, 0));
        List<Movement> movements = RoadScenario.movements(road);
        assertEquals(11, movements.size());
        assertEquals(List.of(new Movement(Approach.NORTH, Turn.STRAIGHT), new Movement(Approach.NORTH, Turn.RIGHT),
                new Movement(Approach.EAST, Turn.LEFT)), movements.subList(0, 3));
        assertEquals("North straight", RoadNames.of(movements.getFirst()));
    }

    /** The existing timing policy has room for as many phases as the editor offers. */
    @ParameterizedTest
    @ValueSource(ints = {RoadScenario.MIN_PHASES, 3, 4, 5, RoadScenario.MAX_PHASES})
    void everyNumberOfPhasesFitsTheCycle(int phases) {
        TimingConfig timing = TimingConfig.DEFAULT;
        double green = timing.budget(phases);
        assertEquals(timing.cycle(), green + phases * timing.clearance(), 1e-9);
        assertTrue(green >= phases * timing.min());
    }
}
