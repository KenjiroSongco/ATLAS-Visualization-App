package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.LaneUse;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Which vehicles fit which roads, and the advice about those that do not. */
class VehicleFitTest {
    private static final RoadLayout STANDARD = RoadPreset.STANDARD_URBAN.layout();
    private static final RoadLayout MAJOR = RoadPreset.MAJOR_INTERSECTION.layout();
    private static final VehicleMix ALL = VehiclePreset.ALL_TYPES.mix();

    private static List<String> problems(RoadLayout road, VehicleMix mix) {
        return ScenarioDraft.of(road).withVehicles(mix).check().problems();
    }

    private static VehicleMix only(VehicleType type) {
        return new VehicleMix(Map.of(type, 100));
    }

    /** Buses need the wide corners of the major intersection. Everything else goes everywhere. */
    @ParameterizedTest
    @EnumSource(VehiclePreset.class)
    void presetsFitTheRoadsTheyAreSaidTo(VehiclePreset vehicles) {
        for (RoadPreset road : RoadPreset.values())
            for (PhaseScheme scheme : PhaseScheme.values()) {
                ScenarioDraft draft = ScenarioDraft.of(road.layout()).withScheme(scheme).withVehicles(vehicles.mix());
                boolean fits = vehicles != VehiclePreset.ALL_TYPES || road == RoadPreset.MAJOR_INTERSECTION;
                assertEquals(fits, draft.check().problems().isEmpty(),
                        road + ", " + scheme + ": " + draft.check().problems());
                if (fits) assertEquals(vehicles.mix(), draft.build().vehicles());
            }
    }

    @ParameterizedTest
    @EnumSource(VehicleType.class)
    void everyTypeFitsTheMajorIntersection(VehicleType type) {
        assertEquals(List.of(), problems(MAJOR, only(type)));
        assertEquals(type == VehicleType.BUS, !problems(STANDARD, only(type)).isEmpty());
    }

    /** What could be applied before there were vehicles to choose still can be. */
    @ParameterizedTest
    @EnumSource(RoadPreset.class)
    void smallVehiclesFitTheNarrowestLanesAndTightestCorners(RoadPreset preset) {
        RoadLayout road = preset.layout().withLaneWidth(RoadLayout.MIN_LANE_WIDTH)
                .withCornerRadius(RoadLayout.MIN_CORNER_RADIUS);
        List<SignalGroup> phases = ScenarioDraft.of(road).check().phases();
        assertFalse(phases.isEmpty());
        for (VehiclePreset vehicles : List.of(VehiclePreset.CARS_ONLY, VehiclePreset.PRIVATE_VEHICLES))
            assertEquals(List.of(), VehicleFit.faults(road, phases, vehicles.mix().types()));
    }

    @Test void theAdviceForBusesNamesMeasurementsThatWork() {
        assertEquals(List.of("Buses would drive over the curb at North right and 3 other movements. "
                + "Use a corner radius of 7.5 m or a lane width of 4 m, or set the share of buses to 0 %."),
                problems(STANDARD, ALL));
        assertEquals(List.of(), problems(STANDARD.withCornerRadius(7.5), ALL));
        assertEquals(List.of(), problems(STANDARD.withLaneWidth(4), ALL));
        assertFalse(problems(STANDARD.withCornerRadius(7), ALL).isEmpty(), "no smaller one does");
        assertFalse(problems(STANDARD.withLaneWidth(3.75), ALL).isEmpty(), "no smaller one does");
    }

    @Test void wideVehiclesNeedRoomInTheirLanes() {
        List<String> problems = problems(MAJOR.withLaneWidth(RoadLayout.MIN_LANE_WIDTH), ALL);
        assertEquals(1, problems.size(), "one thing to do about it");
        String problem = problems.getFirst();
        assertTrue(problem.startsWith("Trucks and buses need lanes of at least 3 m for room on both sides."), problem);
        assertTrue(problem.endsWith(
                " Use a lane width of 3.5 m, or set the shares of trucks and buses to 0 %."), problem);
        assertEquals(List.of(), problems(MAJOR.withLaneWidth(3.5), ALL));
    }

    /** The lanes are far enough apart for cars, but the ends of buses swing out in the bend. */
    @Test void longVehiclesNeedMoreSpaceBetweenLanesThatTurnTogether() {
        RoadLayout road = STANDARD.withLaneWidth(4)
                .withLaneUse(Approach.NORTH, 0, LaneUse.CLOSED.with(Turn.RIGHT, 0))
                .withLaneUse(Approach.NORTH, 1, LaneUse.CLOSED.with(Turn.RIGHT, 1));
        assertEquals(List.of(), problems(road, VehiclePreset.CITY_STREETS.mix()));
        assertEquals(List.of("NS thru releases two lanes for North right, where buses would come too close to each "
                + "other. Use a corner radius of 6 m or a lane width of 4.25 m, or set the share of buses to 0 %."),
                problems(road, ALL));
        assertEquals(List.of(), problems(road.withCornerRadius(6), ALL));
        assertEquals(List.of(), problems(road.withLaneWidth(4.25), ALL));
    }

    @Test void theAdviceIsStillGivenWhileThePhasesHaveProblems() {
        ScenarioDraft draft = ScenarioDraft.of(STANDARD).withVehicles(ALL)
                .withScheme(PhaseScheme.CUSTOM).withCustomPhases(3);
        List<String> problems = draft.check().problems();
        assertEquals(3, problems.size());
        assertTrue(problems.getLast().contains("a corner radius of 7.5 m"), problems.getLast());
        assertEquals(List.of(), draft.check().phases());
    }

    @Test void aWrongTotalIsReportedTogetherWithWhatDoesNotFit() {
        ScenarioDraft draft = ScenarioDraft.of(STANDARD).withShare(VehicleType.BUS, 10);
        assertEquals(2, draft.check().problems().size());
        assertEquals("The vehicle shares add up to 110 %. Take away 10 % to reach 100 %.",
                draft.check().problems().getLast());
        assertThrows(IllegalStateException.class, draft::build);
        assertEquals(10, draft.shares().get(VehicleType.BUS), "nothing is dropped or evened out");
        ScenarioDraft even = draft.withShare(VehicleType.CAR, 90).withRoad(MAJOR);
        assertEquals(new VehicleMix(Map.of(VehicleType.CAR, 90, VehicleType.BUS, 10)), even.build().vehicles());
        assertThrows(IllegalArgumentException.class, () -> draft.withShare(VehicleType.CAR, -1));
    }

    @Test void theVehiclesStayWhenTheRoadOrThePhasesChange() {
        ScenarioDraft draft = ScenarioDraft.of(STANDARD).withVehicles(ALL);
        assertEquals(ALL.shares(), draft.withRoad(MAJOR).withScheme(PhaseScheme.CUSTOM).withCustomPhases(5).shares());
        assertEquals(EnumSet.allOf(VehicleType.class), draft.shares().keySet());
    }

    @Test void aScenarioCannotHaveVehiclesThatDoNotFit() {
        assertEquals(VehiclePreset.CARS_ONLY.mix(), new RoadScenario(STANDARD, AdvancedDemo.GROUPS).vehicles());
        var error = assertThrows(IllegalArgumentException.class,
                () -> new RoadScenario(STANDARD, AdvancedDemo.GROUPS, ALL));
        assertTrue(error.getMessage().startsWith("Buses would drive over the curb"), error.getMessage());
    }
}
