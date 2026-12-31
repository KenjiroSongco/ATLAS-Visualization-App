package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.LaneUse;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import atlas.simulation.PhaseScheme;
import atlas.simulation.RoadScenario;
import atlas.simulation.ScenarioDraft;
import atlas.simulation.VehicleMix;
import atlas.simulation.VehiclePreset;
import atlas.simulation.VehicleType;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Drafts, typed measurements and what is applied. JavaFX is never started. */
class RoadEditorModelTest {
    private final RoadEditorModel model = new RoadEditorModel();

    /** Takes a lane away that traffic from the north and the east needs. */
    private void breakTheRoad() {
        model.editRoad(road -> road.withLaneCounts(Approach.WEST, 2, 1));
    }

    @Test void itStartsWithAUsableRoadThatIsNotAppliedYet() {
        assertEquals(RoadPreset.STANDARD_URBAN.layout(), model.draft().road());
        assertEquals(List.of(), model.problems());
        assertTrue(model.canApply());
        assertFalse(model.isApplied());
        assertNull(model.applied());
        assertEquals("Ready to apply", model.status());
    }

    @Test void applyingGivesTheRoadAndItsPhases() {
        model.usePreset(RoadPreset.DEDICATED_TURNS);
        model.edit(draft -> draft.withScheme(PhaseScheme.SEQUENTIAL));
        model.apply();
        assertEquals(RoadPreset.DEDICATED_TURNS.layout(), model.applied().road());
        assertEquals(4, model.applied().phases().size());
        assertTrue(model.isApplied());
        assertEquals("Applied", model.status());
    }

    @Test void anInvalidDraftNeverTouchesWhatIsApplied() {
        model.apply();
        RoadScenario applied = model.applied();
        breakTheRoad();
        assertEquals("2 things to fix", model.status());
        assertFalse(model.canApply());
        assertThrows(IllegalStateException.class, model::apply);
        assertSame(applied, model.applied());

        // Two edits on different arms belong together. The first one alone is not enough.
        model.editRoad(road -> road.withDefaultConnections(Approach.EAST));
        assertEquals("1 thing to fix", model.status());
        model.editRoad(road -> road.withLaneUse(Approach.NORTH, 1,
                road.arm(Approach.NORTH).inbound().get(1).with(Turn.RIGHT, 0)));
        assertTrue(model.canApply());
        assertSame(applied, model.applied(), "until it is applied");
        model.apply();
        assertEquals(1, model.applied().road().arm(Approach.WEST).outboundLanes());
    }

    @Test void undoGoesBackToWhatWasAppliedLast() {
        breakTheRoad();
        ScenarioDraft broken = model.draft();
        model.undo();
        assertEquals(broken, model.draft(), "nothing to go back to");

        model.usePreset(RoadPreset.RESIDENTIAL);
        model.apply();
        breakTheRoad();
        model.enter(RoadDimension.CORNER_RADIUS, "?");
        model.undo();
        assertEquals(RoadPreset.RESIDENTIAL.layout(), model.draft().road());
        assertTrue(model.isApplied());
        assertNull(model.entryProblem(RoadDimension.CORNER_RADIUS));
    }

    @Test void aMeasurementThatCannotBeUsedLeavesTheRoadAloneAndBlocksApplying() {
        model.enter(RoadDimension.LANE_WIDTH, "4");
        assertEquals(4, model.draft().road().laneWidth());
        model.enter(RoadDimension.LANE_WIDTH, "9");
        assertEquals(4, model.draft().road().laneWidth());
        assertEquals(List.of("Lane width must be a number from 2.75 to 4.5 m."), model.problems());
        assertFalse(model.canApply());
        assertThrows(IllegalStateException.class, model::apply);

        model.enter(RoadDimension.CORNER_RADIUS, "12");
        assertEquals(12, model.draft().road().cornerRadius());
        assertFalse(model.canApply(), "the other one is still wrong");
        model.enter(RoadDimension.LANE_WIDTH, "4");
        assertTrue(model.canApply());
    }

    @Test void aPresetReplacesTheRoadAndTheTypedTextButNotThePhases() {
        model.edit(draft -> draft.withScheme(PhaseScheme.SEQUENTIAL));
        model.enter(RoadDimension.LANE_WIDTH, "");
        model.usePreset(RoadPreset.MAJOR_INTERSECTION);
        assertEquals(List.of(), model.problems());
        assertEquals(PhaseScheme.SEQUENTIAL, model.draft().scheme());
        assertEquals(RoadPreset.MAJOR_INTERSECTION, RoadEditorModel.presetOf(model.draft().road()));
        model.editRoad(road -> road.withLaneUse(Approach.SOUTH, 0, LaneUse.CLOSED.with(Turn.STRAIGHT, 0)));
        assertNull(RoadEditorModel.presetOf(model.draft().road()), "a road of its own now");
    }

    @Test void everyChangeIsAnnounced() {
        int[] changes = {0};
        model.setOnChange(() -> changes[0]++);
        model.selectArm(Approach.EAST);
        breakTheRoad();
        model.enter(RoadDimension.LANE_WIDTH, "x");
        model.usePreset(RoadPreset.STANDARD_URBAN);
        model.apply();
        model.undo();
        assertEquals(6, changes[0]);
        assertEquals(Approach.EAST, model.arm());
    }

    @Test void aVehiclePresetReplacesTheSharesButNotTheRoad() {
        model.usePreset(RoadPreset.MAJOR_INTERSECTION);
        model.enterShare(VehicleType.CAR, "?");
        model.useVehicles(VehiclePreset.ALL_TYPES);
        assertEquals(List.of(), model.problems());
        assertEquals(VehiclePreset.ALL_TYPES, RoadEditorModel.vehiclePresetOf(model.draft()));
        model.apply();
        assertEquals(VehiclePreset.ALL_TYPES.mix(), model.applied().vehicles());
        assertEquals(RoadPreset.MAJOR_INTERSECTION.layout(), model.applied().road());

        model.usePreset(RoadPreset.STANDARD_URBAN);
        assertEquals(VehiclePreset.ALL_TYPES.mix().shares(), model.draft().shares(), "no share is dropped");
        assertFalse(model.canApply(), "buses do not fit");
        assertEquals(RoadPreset.MAJOR_INTERSECTION.layout(), model.applied().road());
    }

    @Test void customSharesHaveToAddUp() {
        assertTrue(model.sharesAddUp());
        model.enterShare(VehicleType.CAR, "70");
        assertFalse(model.sharesAddUp());
        assertNull(RoadEditorModel.vehiclePresetOf(model.draft()));
        assertEquals(List.of("The vehicle shares add up to 70 %. Add 30 % to reach 100 %."), model.problems());
        assertThrows(IllegalStateException.class, model::apply);
        model.enterShare(VehicleType.TRICYCLE, " 30 ");
        model.apply();
        assertEquals(new VehicleMix(Map.of(VehicleType.CAR, 70, VehicleType.TRICYCLE, 30)), model.applied().vehicles());
    }

    @Test void aShareThatCannotBeUsedBlocksApplyingUntilItIsFixedOrUndone() {
        model.apply();
        RoadScenario applied = model.applied();
        model.enterShare(VehicleType.BUS, "-5");
        assertEquals(List.of("The share of buses must be a whole number from 0 to 100."), model.problems());
        assertEquals(applied.vehicles().shares(), model.draft().shares());
        assertFalse(model.sharesAddUp());
        assertFalse(model.isApplied());
        assertThrows(IllegalStateException.class, model::apply);
        assertSame(applied, model.applied());
        model.undo();
        assertNull(model.shareProblem(VehicleType.BUS));
        assertTrue(model.isApplied());

        model.enterShare(VehicleType.BUS, "x");
        model.enterShare(VehicleType.BUS, "0");
        assertTrue(model.canApply());
    }

    @Test void noRoadPresetIsChosenWhileAMeasurementCannotBeUsed() {
        for (RoadDimension dimension : RoadDimension.values()) {
            assertEquals(RoadPreset.STANDARD_URBAN, model.chosenPreset());
            model.enter(dimension, "wide");
            assertNull(model.chosenPreset(), dimension + " is not the preset's");
            assertEquals(RoadPreset.STANDARD_URBAN.layout(), model.draft().road(), "the last usable road stays");
            assertEquals(VehiclePreset.CARS_ONLY, model.chosenVehicles(), "the vehicles are not affected");

            model.usePreset(RoadPreset.STANDARD_URBAN);
            assertNull(model.entryProblem(dimension));
            assertEquals(RoadPreset.STANDARD_URBAN, model.chosenPreset());

            model.enter(dimension, "wide");
            model.enter(dimension, RoadDimension.format(dimension.of(RoadPreset.STANDARD_URBAN.layout())));
        }
        assertEquals(RoadPreset.STANDARD_URBAN, model.chosenPreset(), "typing the preset's number is enough");
    }

    @Test void noVehiclePresetIsChosenWhileAShareCannotBeUsed() {
        model.useVehicles(VehiclePreset.ALL_TYPES);
        model.enterShare(VehicleType.BUS, "-5");
        assertNull(model.chosenVehicles());
        assertEquals(VehiclePreset.ALL_TYPES.mix().shares(), model.draft().shares(), "the last usable shares stay");
        assertEquals(RoadPreset.STANDARD_URBAN, model.chosenPreset(), "the road is not affected");

        model.useVehicles(VehiclePreset.ALL_TYPES);
        assertNull(model.shareProblem(VehicleType.BUS));
        assertEquals(VehiclePreset.ALL_TYPES, model.chosenVehicles());

        model.enterShare(VehicleType.BUS, "-5");
        model.enterShare(VehicleType.BUS, String.valueOf(VehiclePreset.ALL_TYPES.mix().shares().get(VehicleType.BUS)));
        assertEquals(VehiclePreset.ALL_TYPES, model.chosenVehicles(), "typing the preset's number is enough");
    }

    @Test void demandThatCannotBeUsedBlocksApplyingUntilItIsFixedOrUndone() {
        model.apply();
        RoadScenario applied = model.applied();
        model.selectArm(Approach.WEST);
        model.enterDemand(DemandField.START_RATE, "3601");
        assertEquals(List.of("West, arrivals per hour at first: enter a whole number from 0 to 3600."),
                model.problems());
        assertEquals("3601", model.unusableDemand(DemandField.START_RATE));
        assertEquals(applied.demand(), model.draft().demand());
        assertFalse(model.isApplied());
        model.selectArm(Approach.EAST);
        assertNull(model.unusableDemand(DemandField.START_RATE), "typed for another arm");
        assertThrows(IllegalStateException.class, model::apply);
        assertSame(applied, model.applied());

        model.undo();
        assertTrue(model.isApplied());
        model.enterDemand(DemandField.START_RATE, " 900 ");
        model.apply();
        assertEquals(900, model.applied().demand().arm(Approach.EAST).startRate());
        assertEquals(applied.demand().arm(Approach.WEST), model.applied().demand().arm(Approach.WEST));
    }

    @Test void turnSharesAreTheUsualOnesUntilOneIsChanged() {
        model.enterDemand(DemandField.LEFT, "20");
        assertTrue(model.draft().demand().arm(Approach.NORTH).usualTurns(), "the same number changes nothing");
        model.editRoad(road -> road.withLaneUse(Approach.NORTH, 0,
                road.arm(Approach.NORTH).inbound().getFirst().without(Turn.LEFT)));
        assertEquals(0, DemandField.LEFT.of(model.draft(), Approach.NORTH));
        assertTrue(model.canApply());

        model.enterDemand(DemandField.LEFT, "10");
        assertEquals(110, model.turnTotal());
        assertFalse(model.turnsAddUp());
        model.enterDemand(DemandField.STRAIGHT, "65");
        assertTrue(model.turnsAddUp());
        assertEquals(1, model.problems().size());
        assertTrue(model.problems().getFirst().startsWith("North left has 10 % of the traffic, but no lane permits"));
        model.useUsualShares();
        assertTrue(model.canApply());
    }

    @Test void theSharedNumbersOfTheDemandDoNotDependOnTheArm() {
        model.enterDemand(DemandField.SURGE_FROM, "90");
        assertEquals(List.of("The surge ends at 70 s, but starts at 90 s. It must end later."), model.problems());
        model.enterDemand(DemandField.SURGE_TO, "110");
        model.enterDemand(DemandField.SEED, "1000000");
        model.selectArm(Approach.SOUTH);
        assertEquals("1000000", model.unusableDemand(DemandField.SEED));
        model.enterDemand(DemandField.SEED, "999999");
        assertTrue(model.canApply());
        assertEquals(999_999, model.draft().demand().seed());
    }

    @Test void changingTabsAndPresetsKeepsWhatWasTypedOnTheOtherTab() {
        model.enter(RoadDimension.LANE_WIDTH, "wide");
        model.enterShare(VehicleType.BUS, "-5");
        for (RoadEditorModel.Tab tab : List.of(RoadEditorModel.Tab.VEHICLES, RoadEditorModel.Tab.ROAD)) {
            model.selectTab(tab);
            assertNotNull(model.entryProblem(RoadDimension.LANE_WIDTH));
            assertNotNull(model.shareProblem(VehicleType.BUS));
        }
        model.usePreset(RoadPreset.STANDARD_URBAN);
        assertNotNull(model.shareProblem(VehicleType.BUS), "a road preset is not about the vehicles");
        model.enter(RoadDimension.LANE_WIDTH, "wide");
        model.useVehicles(VehiclePreset.CARS_ONLY);
        assertNotNull(model.entryProblem(RoadDimension.LANE_WIDTH), "vehicles are not about the road");
        assertNull(model.shareProblem(VehicleType.BUS));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "-1", "101", "1000", "12.5", "12,5", "ten", "5 %", "1e1"})
    void otherTextIsNotAShare(String text) {
        assertTrue(RoadEditorModel.parseShare(text).isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "100, 100", "' 7 ', 7", "05, 5"})
    void sharesAreWholeNumbers(String text, int percent) {
        assertEquals(percent, RoadEditorModel.parseShare(text).orElseThrow());
    }

    @ParameterizedTest
    @CsvSource({"LANE_WIDTH, 2.75, 2.75", "LANE_WIDTH, 4.5, 4.5", "LANE_WIDTH, ' 3.25 ', 3.25",
        "LANE_WIDTH, '3,5', 3.5", "LANE_WIDTH, 3., 3", "CORNER_RADIUS, 3, 3", "CORNER_RADIUS, 15.0, 15"})
    void measurementsAreReadAsPeopleTypeThem(RoadDimension dimension, String text, double metres) {
        assertEquals(metres, dimension.parse(text).orElseThrow());
        RoadLayout road = dimension.on(RoadPreset.STANDARD_URBAN.layout(), metres);
        assertEquals(metres, dimension.of(road));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "wide", "-3", "3d", "NaN", "3e0", "3.2.1", "2.74", "15.01", "1000", "3 m"})
    void otherTextIsNotAMeasurement(String text) {
        assertTrue(RoadDimension.CORNER_RADIUS.parse(text).isEmpty());
        assertTrue(RoadDimension.LANE_WIDTH.parse(text).isEmpty());
    }

    @Test void measurementsAreShownWithoutNeedlessZeros() {
        assertEquals("3", RoadDimension.format(3));
        assertEquals("10", RoadDimension.format(10));
        assertEquals("2.75", RoadDimension.format(2.75));
        assertEquals("Corner radius must be a number from 3 to 15 m.", RoadDimension.CORNER_RADIUS.advice());
    }
}
