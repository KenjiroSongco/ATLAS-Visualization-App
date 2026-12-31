package atlas.road;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.LaneUse.Permission;
import atlas.road.LayoutProblem.Kind;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Presets, edits and the problems they can cause. */
class RoadLayoutTest {
    private static final RoadLayout STANDARD = RoadPreset.STANDARD_URBAN.layout();
    private static final RoadLayout DEDICATED = RoadPreset.DEDICATED_TURNS.layout();

    private static LaneUse use(Turn turn, int target) {
        return LaneUse.CLOSED.with(turn, target);
    }

    private static LayoutProblem onlyProblem(RoadLayout layout) {
        List<LayoutProblem> problems = layout.problems();
        assertEquals(1, problems.size(), problems.toString());
        return problems.getFirst();
    }

    @ParameterizedTest(name = "{0}: {1} north and south, {2} east and west")
    @CsvSource({"RESIDENTIAL, 1, 1", "STANDARD_URBAN, 2, 2", "DEDICATED_TURNS, 3, 3",
        "MAJOR_INTERSECTION, 4, 4", "ASYMMETRIC, 3, 1"})
    void presetsHaveTheApprovedLanesAndNoProblems(RoadPreset preset, int northSouth, int eastWest) {
        RoadLayout layout = preset.layout();
        for (Approach approach : Approach.values()) {
            int lanes = approach == Approach.NORTH || approach == Approach.SOUTH ? northSouth : eastWest;
            assertEquals(lanes, layout.arm(approach).inboundLanes());
            assertEquals(lanes, layout.arm(approach).outboundLanes());
        }
        assertEquals(List.of(), layout.problems());
        assertFalse(preset.title().isBlank());
    }

    @ParameterizedTest
    @EnumSource(Approach.class)
    void presetsUseTheirLanesAsApproved(Approach approach) {
        assertEquals(List.of(use(Turn.LEFT, 0).with(Turn.STRAIGHT, 0).with(Turn.RIGHT, 0)),
                RoadPreset.RESIDENTIAL.layout().arm(approach).inbound());
        assertEquals(List.of(use(Turn.LEFT, 0).with(Turn.STRAIGHT, 0), use(Turn.STRAIGHT, 1).with(Turn.RIGHT, 1)),
                STANDARD.arm(approach).inbound());
        assertEquals(List.of(use(Turn.LEFT, 0), use(Turn.STRAIGHT, 1), use(Turn.RIGHT, 2)),
                DEDICATED.arm(approach).inbound());
        assertEquals(List.of(use(Turn.LEFT, 0), use(Turn.STRAIGHT, 1), use(Turn.STRAIGHT, 2), use(Turn.RIGHT, 3)),
                RoadPreset.MAJOR_INTERSECTION.layout().arm(approach).inbound());
    }

    @Test void asymmetricTurnsLeadToLanesThatExist() {
        RoadLayout layout = RoadPreset.ASYMMETRIC.layout();
        assertEquals(List.of(use(Turn.LEFT, 0), use(Turn.STRAIGHT, 1), use(Turn.RIGHT, 0)),
                layout.arm(Approach.NORTH).inbound());
        assertEquals(List.of(use(Turn.LEFT, 0).with(Turn.STRAIGHT, 0).with(Turn.RIGHT, 2)),
                layout.arm(Approach.EAST).inbound());
    }

    @Test void aTurnIsDedicatedSharedOrProhibited() {
        LaneUse shared = use(Turn.LEFT, 0).with(Turn.STRAIGHT, 1);
        assertEquals(Permission.SHARED, shared.permission(Turn.LEFT));
        assertEquals(Permission.PROHIBITED, shared.permission(Turn.RIGHT));
        assertEquals(Permission.DEDICATED, shared.without(Turn.LEFT).permission(Turn.STRAIGHT));
        assertEquals(1, shared.without(Turn.LEFT).targets().get(Turn.STRAIGHT));
        assertEquals(LaneUse.CLOSED, use(Turn.LEFT, 0).without(Turn.LEFT));
        assertEquals(2, shared.with(Turn.LEFT, 2).targets().get(Turn.LEFT));
        assertEquals(0, shared.targets().get(Turn.LEFT), "the original stays the same");
    }

    @ParameterizedTest
    @EnumSource(Approach.class)
    void anEditChangesOnlyItsArm(Approach edited) {
        List<RoadLayout> edits = List.of(
                STANDARD.withLaneCounts(edited, 4, 1),
                STANDARD.withLaneCounts(edited, 2, 3),
                STANDARD.withLaneUse(edited, 0, use(Turn.LEFT, 1)),
                STANDARD.withArm(edited, new ArmLayout(List.of(use(Turn.RIGHT, 0)), 4)));
        for (RoadLayout layout : edits) {
            assertNotEquals(STANDARD.arm(edited), layout.arm(edited));
            for (Approach other : Approach.values())
                if (other != edited) assertEquals(STANDARD.arm(other), layout.arm(other));
        }
        assertEquals(2, STANDARD.arm(edited).inboundLanes());
    }

    @Test void inboundAndOutboundLanesChangeIndependently() {
        RoadLayout layout = DEDICATED.withLaneUse(Approach.NORTH, 1, use(Turn.STRAIGHT, 2));
        RoadLayout outbound = layout.withLaneCounts(Approach.NORTH, 3, 4);
        assertEquals(4, outbound.arm(Approach.NORTH).outboundLanes());
        assertEquals(layout.arm(Approach.NORTH).inbound(), outbound.arm(Approach.NORTH).inbound(),
                "connections survive a change of the outbound lanes");
        RoadLayout inbound = layout.withLaneCounts(Approach.NORTH, 2, 3);
        assertEquals(2, inbound.arm(Approach.NORTH).inboundLanes());
        assertEquals(3, inbound.arm(Approach.NORTH).outboundLanes());
        assertEquals(List.of(), inbound.problems());
    }

    /** Every combination of the inbound lanes and the three exits they can lead to. */
    @Test void defaultConnectionsFitAnyArmsButOne() {
        for (int in = 1; in <= 4; in++)
            for (int left = 1; left <= 4; left++)
                for (int opposite = 1; opposite <= 4; opposite++)
                    for (int right = 1; right <= 4; right++) {
                        RoadLayout layout = RoadPreset.RESIDENTIAL.layout()
                                .withLaneCounts(Approach.EAST, 1, left)
                                .withLaneCounts(Approach.SOUTH, 1, opposite)
                                .withLaneCounts(Approach.WEST, 1, right)
                                .withLaneCounts(Approach.NORTH, in, 1)
                                .withDefaultConnections(Approach.NORTH);
                        String what = in + " inbound, exits " + left + ", " + opposite + ", " + right;
                        if (in == 4 && opposite == 1)
                            assertEquals(Kind.SAME_EXIT_LANE, onlyProblem(layout).kind(), what);
                        else assertEquals(List.of(), layout.problems(), what);
                    }
    }

    @Test void removingAnOutboundLaneNamesTheConnectionsThatLostIt() {
        RoadLayout layout = STANDARD.withLaneCounts(Approach.WEST, 2, 1);
        List<LayoutProblem> problems = layout.problems();
        // West receives the right turn from the north and one of the lanes straight on from the east.
        assertEquals(List.of(Approach.NORTH, Approach.EAST), problems.stream().map(LayoutProblem::approach).toList());
        LayoutProblem first = problems.getFirst();
        assertEquals(Kind.MISSING_EXIT_LANE, first.kind());
        assertEquals(1, first.lane());
        assertEquals(List.of(new Connection(new Movement(Approach.NORTH, Turn.RIGHT), 1, 1)), first.connections());
        assertEquals("North lane 2 turning right leads to West outbound lane 2, which does not exist. "
                + "Choose lane 1, add an outbound lane or prohibit the movement.", first.message());

        RoadLayout repaired = layout
                .withLaneUse(Approach.NORTH, 1, layout.arm(Approach.NORTH).inbound().get(1).with(Turn.RIGHT, 0))
                .withDefaultConnections(Approach.EAST);
        assertEquals(List.of(), repaired.problems());
    }

    @Test void twoLanesMayNotLeadToTheSameOutboundLane() {
        LayoutProblem problem = onlyProblem(DEDICATED.withLaneUse(Approach.SOUTH, 2, use(Turn.STRAIGHT, 1)));
        assertEquals(Kind.SAME_EXIT_LANE, problem.kind());
        assertEquals(Approach.SOUTH, problem.approach());
        assertEquals(2, problem.lane());
        Movement straight = new Movement(Approach.SOUTH, Turn.STRAIGHT);
        assertEquals(List.of(new Connection(straight, 2, 1), new Connection(straight, 1, 1)), problem.connections());
        assertTrue(problem.message().startsWith("South lane 3 going straight and South lane 2 going straight"),
                problem.message());
    }

    @Test void lanesMayNotCrossEachOther() {
        LayoutProblem turns = onlyProblem(DEDICATED.withLaneUse(Approach.EAST, 1, use(Turn.RIGHT, 0))
                .withLaneUse(Approach.EAST, 2, use(Turn.STRAIGHT, 2)));
        assertEquals(Kind.CROSSING, turns.kind());
        assertEquals(2, turns.lane());

        LayoutProblem targets = onlyProblem(DEDICATED.withLaneUse(Approach.EAST, 1, use(Turn.STRAIGHT, 2))
                .withLaneUse(Approach.EAST, 2, use(Turn.STRAIGHT, 1)));
        assertEquals(Kind.CROSSING, targets.kind());
        assertTrue(targets.message().contains("Swap"), targets.message());

        assertEquals(List.of(), DEDICATED.withLaneUse(Approach.EAST, 1, use(Turn.LEFT, 1)).problems(),
                "two lanes may turn left side by side");
    }

    @Test void aLaneNeedsAMovement() {
        LayoutProblem problem = onlyProblem(DEDICATED.withLaneUse(Approach.WEST, 1, LaneUse.CLOSED));
        assertEquals(Kind.UNUSED_LANE, problem.kind());
        assertEquals(Approach.WEST, problem.approach());
        assertEquals(1, problem.lane());
        assertEquals(List.of(), problem.connections());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 5, Integer.MAX_VALUE})
    void rejectsLaneCountsOutsideOneToFour(int lanes) {
        assertThrows(IllegalArgumentException.class, () -> STANDARD.withLaneCounts(Approach.NORTH, lanes, 2));
        assertThrows(IllegalArgumentException.class, () -> STANDARD.withLaneCounts(Approach.NORTH, 2, lanes));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1, 0, 2, 16, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsUnusableDimensions(double metres) {
        assertThrows(IllegalArgumentException.class, () -> STANDARD.withLaneWidth(metres));
        assertThrows(IllegalArgumentException.class, () -> STANDARD.withCornerRadius(metres));
    }

    @Test void rejectsUnknownLanesAndMissingArms() {
        assertThrows(IllegalArgumentException.class, () -> STANDARD.withLaneUse(Approach.NORTH, 2, use(Turn.LEFT, 0)));
        assertThrows(IllegalArgumentException.class, () -> STANDARD.withLaneUse(Approach.NORTH, -1, use(Turn.LEFT, 0)));
        assertThrows(IllegalArgumentException.class, () -> use(Turn.LEFT, -1));
        Map<Approach, ArmLayout> arms = new EnumMap<>(STANDARD.arms());
        arms.remove(Approach.WEST);
        assertThrows(IllegalArgumentException.class, () -> new RoadLayout(arms, 3.5, 4));
    }

    @Test void layoutsCannotBeChangedFromOutside() {
        Map<Approach, ArmLayout> arms = new EnumMap<>(STANDARD.arms());
        RoadLayout layout = new RoadLayout(arms, 3.5, 4);
        arms.clear();
        assertEquals(STANDARD, layout);
        assertThrows(UnsupportedOperationException.class, () -> layout.arms().clear());

        List<LaneUse> lanes = new ArrayList<>(List.of(use(Turn.LEFT, 0)));
        ArmLayout arm = new ArmLayout(lanes, 1);
        lanes.clear();
        assertEquals(1, arm.inboundLanes());
        assertThrows(UnsupportedOperationException.class, () -> arm.inbound().clear());
        assertThrows(UnsupportedOperationException.class, () -> arm.inbound().getFirst().targets().clear());
    }
}
