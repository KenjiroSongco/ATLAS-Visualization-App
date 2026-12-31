package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.LaneUse;
import atlas.road.LayoutProblem;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Phases that are made for a road, chosen by hand and checked. */
class ScenarioDraftTest {
    private static final RoadLayout STANDARD = RoadPreset.STANDARD_URBAN.layout();
    private static final Movement NORTH_LEFT = new Movement(Approach.NORTH, Turn.LEFT);
    private static final Movement EAST_LEFT = new Movement(Approach.EAST, Turn.LEFT);

    private static ScenarioDraft draft(RoadLayout road, PhaseScheme scheme) {
        return ScenarioDraft.of(road).withScheme(scheme);
    }

    private static List<String> labels(ScenarioDraft draft) {
        return draft.build().phases().stream().map(SignalGroup::label).toList();
    }

    private static RoadLayout withoutLefts(RoadLayout road, Approach... arms) {
        for (Approach arm : arms)
            road = road.withLaneUse(arm, 0, road.arm(arm).inbound().getFirst().without(Turn.LEFT));
        return road;
    }

    @ParameterizedTest
    @EnumSource(RoadPreset.class)
    void everySchemeReleasesEachMovementOfAPresetOnce(RoadPreset preset) {
        for (PhaseScheme scheme : PhaseScheme.values()) {
            ScenarioDraft draft = draft(preset.layout(), scheme);
            assertEquals(List.of(), draft.check().problems(), scheme.toString());
            RoadScenario scenario = draft.build();
            assertEquals(preset.layout(), scenario.road());
            List<Movement> released = scenario.phases().stream()
                    .flatMap(phase -> phase.movements().stream()).toList();
            assertEquals(12, released.size(), scheme.toString());
            assertEquals(new HashSet<>(RoadScenario.movements(preset.layout())), new HashSet<>(released));
        }
    }

    @Test void separateLeftsAreThePhasesOfTheAdvancedDemonstration() {
        assertEquals(AdvancedDemo.GROUPS, ScenarioDraft.of(STANDARD).build().phases());
    }

    @Test void sequentialPhasesReleaseOneArmEach() {
        List<SignalGroup> phases = draft(STANDARD, PhaseScheme.SEQUENTIAL).build().phases();
        assertEquals(List.of("North", "East", "South", "West"), phases.stream().map(SignalGroup::label).toList());
        for (Approach approach : Approach.values())
            assertTrue(phases.get(approach.ordinal()).movements().stream()
                    .allMatch(movement -> movement.approach() == approach));
    }

    @Test void opposingArmsShareAPhaseOnlyWhereNothingConflicts() {
        assertEquals(List.of("North", "South", "East", "West"), labels(draft(STANDARD, PhaseScheme.OPPOSING)));
        RoadLayout northSouth = withoutLefts(STANDARD, Approach.NORTH, Approach.SOUTH);
        assertEquals(List.of("NS", "East", "West"), labels(draft(northSouth, PhaseScheme.OPPOSING)));
        RoadLayout none = withoutLefts(STANDARD, Approach.values());
        assertEquals(List.of("NS", "EW"), labels(draft(none, PhaseScheme.OPPOSING)));
        assertEquals(List.of("NS thru", "EW thru"), labels(draft(none, PhaseScheme.PROTECTED_LEFTS)),
                "phases that nobody needs are left out");
    }

    @Test void leftTurnsThatComeTooCloseCannotShareAPhase() {
        RoadLayout road = STANDARD;
        for (Approach arm : List.of(Approach.NORTH, Approach.SOUTH))
            road = road.withLaneUse(arm, 0, LaneUse.CLOSED.with(Turn.LEFT, 0))
                    .withLaneUse(arm, 1, LaneUse.CLOSED.with(Turn.LEFT, 1));
        assertEquals(List.of(), road.problems(), "the lanes themselves are fine");
        assertEquals(List.of("NS left releases North left and South left together, but their paths come too close. "
                + "Give one of them another phase."), ScenarioDraft.of(road).check().problems());
        assertEquals(List.of(), draft(road, PhaseScheme.SEQUENTIAL).check().problems());
    }

    /** The straight lane crosses over to the far side and gets in the way of the right turn beside it. */
    @Test void targetLanesOfOneArmCanMakeAPhaseImpossible() {
        RoadLayout road = STANDARD.withCornerRadius(3)
                .withLaneCounts(Approach.WEST, 1, 4).withLaneCounts(Approach.SOUTH, 2, 4)
                .withLaneUse(Approach.NORTH, 0, LaneUse.CLOSED.with(Turn.LEFT, 0).with(Turn.STRAIGHT, 3))
                .withLaneUse(Approach.NORTH, 1, LaneUse.CLOSED.with(Turn.RIGHT, 0));
        assertEquals(List.of(), road.problems());
        ScenarioDraft sequential = draft(road, PhaseScheme.SEQUENTIAL);
        assertEquals(List.of("North releases North straight and North right together, but their paths come too "
                + "close. Give one of them another phase."), sequential.check().problems());

        ScenarioDraft custom = sequential.withScheme(PhaseScheme.CUSTOM).withCustomPhases(5)
                .withPhase(new Movement(Approach.NORTH, Turn.RIGHT), 4);
        assertEquals(List.of(), custom.check().problems());
        assertEquals(5, custom.build().phases().size());
    }

    @Test void customPhasesStartFromTheOnesThereAreAndAreKept() {
        ScenarioDraft custom = ScenarioDraft.of(STANDARD).withScheme(PhaseScheme.CUSTOM);
        assertEquals(4, custom.customPhases());
        assertEquals(AdvancedDemo.GROUPS.stream().map(SignalGroup::movements).toList(),
                custom.build().phases().stream().map(SignalGroup::movements).toList());
        assertEquals(List.of("Phase 1", "Phase 2", "Phase 3", "Phase 4"), labels(custom));

        ScenarioDraft changed = custom.withCustomPhases(5).withPhase(EAST_LEFT, 4);
        assertEquals(changed, changed.withScheme(PhaseScheme.SEQUENTIAL).withScheme(PhaseScheme.CUSTOM));
        assertEquals(4, custom.customPhases(), "the original stays the same");
    }

    @Test void conflictingCustomPhasesAreRejected() {
        ScenarioDraft draft = draft(STANDARD, PhaseScheme.CUSTOM).withPhase(NORTH_LEFT, 0);
        assertEquals(List.of("Phase 1 releases North left and South straight together, but their paths cross. "
                + "Give one of them another phase. 1 more pair conflicts."), draft.check().problems());
        assertEquals(List.of(), draft.check().phases());
        assertThrows(IllegalStateException.class, draft::build);
        assertEquals(List.of(), draft.withPhase(NORTH_LEFT, 1).check().problems(), "repaired");
    }

    @Test void everyMovementNeedsAPhaseAndEveryPhaseAMovement() {
        ScenarioDraft draft = draft(STANDARD, PhaseScheme.CUSTOM);
        assertEquals(List.of("East left has no phase. Choose one for it.",
                "West left has no phase. Choose one for it."), draft.withCustomPhases(3).check().problems());
        assertEquals(List.of("Phase 5 has no movement. Give it one or use fewer phases."),
                draft.withCustomPhases(5).check().problems());
        assertEquals(List.of(), draft.withCustomPhases(5).withPhase(EAST_LEFT, 4).check().problems());
    }

    @Test void aMovementThatIsPermittedLaterNeedsAPhaseThen() {
        RoadLayout closed = withoutLefts(STANDARD, Approach.NORTH);
        ScenarioDraft draft = draft(closed, PhaseScheme.CUSTOM);
        assertEquals(List.of(), draft.check().problems());
        assertEquals(List.of("North left has no phase. Choose one for it."),
                draft.withRoad(STANDARD).check().problems());
        ScenarioDraft again = draft.withRoad(STANDARD).withPhase(NORTH_LEFT, 1).withRoad(closed);
        assertEquals(List.of(), again.check().problems(), "an unused choice does no harm");
        assertEquals(List.of(), again.withRoad(STANDARD).check().problems(), "and is kept");
    }

    @Test void problemsOfTheRoadComeFirstAndAlone() {
        RoadLayout broken = STANDARD.withLaneCounts(Approach.WEST, 2, 1);
        ScenarioDraft draft = draft(STANDARD, PhaseScheme.CUSTOM).withCustomPhases(2).withRoad(broken);
        assertEquals(broken.problems().stream().map(LayoutProblem::message).toList(), draft.check().problems());
        assertEquals(2, draft.check().problems().size());
        assertThrows(IllegalStateException.class, draft::build);
    }

    @Test void thereAreTwoToSixCustomPhases() {
        ScenarioDraft draft = ScenarioDraft.of(STANDARD);
        for (int count : new int[] {1, 7})
            assertThrows(IllegalArgumentException.class, () -> draft.withCustomPhases(count));
        for (int phase : new int[] {-1, 4})
            assertThrows(IllegalArgumentException.class, () -> draft.withPhase(NORTH_LEFT, phase));
        ScenarioDraft six = draft(STANDARD, PhaseScheme.CUSTOM).withCustomPhases(6)
                .withPhase(EAST_LEFT, 4).withPhase(NORTH_LEFT, 5);
        assertEquals(List.of("Phase 1", "Phase 2", "Phase 3", "Phase 4", "Phase 5", "Phase 6"), labels(six));
    }
}
