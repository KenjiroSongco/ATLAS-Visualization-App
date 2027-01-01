package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import atlas.simulation.DemandSchedule.Trip;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** What demand is accepted, and the vehicles that it turns into. */
class DemandTest {
    private static final RoadLayout STANDARD = RoadPreset.STANDARD_URBAN.layout();
    private static final VehicleMix CITY = VehiclePreset.CITY_STREETS.mix();
    private static final Surge NO_SURGE = new Surge(0, 1, 0);

    private static RoadLayout withoutLefts() {
        RoadLayout road = STANDARD;
        for (Approach arm : Approach.values())
            road = road.withLaneUse(arm, 0, road.arm(arm).inbound().getFirst().without(Turn.LEFT));
        return road;
    }

    private static Demand everywhere(ArmDemand arm, Surge surge) {
        return new Demand(Map.of(Approach.NORTH, arm, Approach.EAST, arm, Approach.SOUTH, arm, Approach.WEST, arm),
                surge, 7);
    }

    private static List<Trip> trips(Demand demand) {
        return DemandSchedule.of(STANDARD, CITY, demand).trips();
    }

    private static long count(Demand demand, Predicate<Trip> choice) {
        return trips(demand).stream().filter(choice).count();
    }

    @Test void numbersOutOfTheirRangeAreRejected() {
        ArmDemand arm = Demand.USUAL.arm(Approach.NORTH);
        assertThrows(IllegalArgumentException.class, () -> arm.withQueue(-1));
        assertThrows(IllegalArgumentException.class, () -> arm.withQueue(ArmDemand.MAX_QUEUE + 1));
        assertThrows(IllegalArgumentException.class, () -> arm.withRates(0, ArmDemand.MAX_RATE + 1));
        assertThrows(IllegalArgumentException.class, () -> arm.withTurns(Map.of(Turn.LEFT, 101)));
        assertThrows(IllegalArgumentException.class, () -> new Surge(0, Surge.LATEST + 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Surge(0, 10, Surge.MAX_EXTRA + 1));
        assertThrows(IllegalArgumentException.class, () -> Demand.USUAL.withSeed(-1));
        assertThrows(IllegalArgumentException.class, () -> new Demand(Map.of(), NO_SURGE, 0));
    }

    @Test void theUsualSharesFollowWhatTheRoadPermits() {
        ArmDemand arm = Demand.USUAL.arm(Approach.NORTH);
        assertEquals(Map.of(Turn.LEFT, 20, Turn.STRAIGHT, 60, Turn.RIGHT, 20), arm.turnsOn(STANDARD, Approach.NORTH));
        assertEquals(Map.of(Turn.LEFT, 0, Turn.STRAIGHT, 75, Turn.RIGHT, 25),
                arm.turnsOn(withoutLefts(), Approach.NORTH));
        assertEquals(List.of(), ScenarioDraft.of(withoutLefts()).check().problems());
    }

    @Test void chosenSharesNeedTheRightTotalAndPermittedTurns() {
        ScenarioDraft draft = ScenarioDraft.of(STANDARD).withDemand(Demand.USUAL.withArm(Approach.EAST,
                arm -> arm.withTurns(Map.of(Turn.LEFT, 30, Turn.STRAIGHT, 60))));
        assertEquals(List.of("The turn shares from East add up to 90 %. Add 10 % to reach 100 %."),
                draft.check().problems());
        assertThrows(IllegalStateException.class, draft::build);

        ScenarioDraft impossible = ScenarioDraft.of(withoutLefts()).withDemand(Demand.USUAL.withArm(Approach.EAST,
                arm -> arm.withTurns(Map.of(Turn.LEFT, 30, Turn.STRAIGHT, 70))));
        assertEquals(List.of("East left has 30 % of the traffic, but no lane permits it. "
                + "Set its share to 0 % or permit the turn."), impossible.check().problems());
        assertEquals(List.of(), impossible.withRoad(STANDARD).check().problems(), "possible on another road");
    }

    @Test void allZeroSharesAreNotTheUsualOnes() {
        ArmDemand arm = Demand.USUAL.arm(Approach.WEST)
                .withTurns(Map.of(Turn.LEFT, 0, Turn.STRAIGHT, 0, Turn.RIGHT, 0));
        assertFalse(arm.usualTurns());
        assertEquals(1, arm.problems(STANDARD, Approach.WEST).size());
    }

    @Test void aSurgeHasToEndAfterItStarts() {
        ScenarioDraft draft = ScenarioDraft.of(STANDARD).withDemand(Demand.USUAL.withSurge(new Surge(50, 50, 10)));
        assertEquals(List.of("The surge ends at 50 s, but starts at 50 s. It must end later."),
                draft.check().problems());
    }

    @Test void aScenarioCannotBeMadeWithDemandThatDoesNotSuitTheRoad() {
        Demand lefts = Demand.USUAL.withArm(Approach.NORTH, arm -> arm.withTurns(Map.of(Turn.LEFT, 100)));
        List<SignalGroup> phases = ScenarioDraft.of(withoutLefts()).check().phases();
        assertThrows(IllegalArgumentException.class,
                () -> new RoadScenario(withoutLefts(), phases, CITY, lefts));
        assertEquals(Demand.USUAL, new RoadScenario(withoutLefts(), phases, CITY).demand());
    }

    @Test void theSameSeedAlwaysGivesTheSameVehicles() {
        assertEquals(trips(Demand.USUAL), trips(Demand.USUAL));
        assertNotEquals(trips(Demand.USUAL), trips(Demand.USUAL.withSeed(57)));
        assertThrows(UnsupportedOperationException.class, () -> trips(Demand.USUAL).clear());
    }

    @Test void changingOneArmLeavesTheTrafficOfTheOthers() {
        Demand changed = Demand.USUAL.withArm(Approach.NORTH, arm -> arm.withQueue(20).withRates(3000, 0));
        Predicate<Trip> elsewhere = trip -> trip.movement().approach() != Approach.NORTH;
        assertEquals(trips(Demand.USUAL).stream().filter(elsewhere).toList(),
                trips(changed).stream().filter(elsewhere).toList());
        assertEquals(20, count(changed, trip -> trip.waitsAtStart() && !elsewhere.test(trip)));
    }

    @ParameterizedTest
    @EnumSource(RoadPreset.class)
    void everyVehicleHasAPermittedRouteAndPlausibleTraits(RoadPreset preset) {
        RoadLayout road = preset.layout();
        List<Trip> trips = DemandSchedule.of(road, CITY, Demand.USUAL).trips();
        assertEquals(trips.size(), new HashSet<>(trips.stream().map(Trip::id).toList()).size(), "ids");
        Trip before = null;
        for (Trip trip : trips) {
            assertTrue(road.connections().contains(trip.connection()), trip::toString);
            assertTrue(CITY.types().contains(trip.type()), trip::toString);
            assertEquals(1, trip.topSpeed() / trip.type().topSpeed(), 0.061, trip::toString);
            assertEquals(1, trip.acceleration() / trip.type().acceleration(), 0.101, trip::toString);
            assertTrue(trip.arrival() < DemandSchedule.LAST_ARRIVAL, trip::toString);
            if (before != null && before.movement().approach() == trip.movement().approach())
                assertTrue(before.arrival() <= trip.arrival(), trip + " is out of order");
            before = trip;
        }
    }

    @Test void theChosenSharesDecideTheRoutes() {
        Demand rights = Demand.USUAL.withArm(Approach.SOUTH, arm -> arm.withTurns(Map.of(Turn.RIGHT, 100)));
        var right = new Movement(Approach.SOUTH, Turn.RIGHT);
        assertTrue(count(rights, trip -> trip.movement().equals(right)) > 8);
        assertEquals(0, count(rights, trip -> trip.movement().approach() == Approach.SOUTH
                && !trip.movement().equals(right)));
    }

    @Test void withoutArrivalsThereIsOnlyTheQueue() {
        Demand queues = everywhere(new ArmDemand(3, 0, 0, Map.of()), new Surge(0, 100, 300));
        assertEquals(12, trips(queues).size());
        assertTrue(trips(queues).stream().allMatch(Trip::waitsAtStart));
    }

    private static ArmArrivals endless(Demand demand, Approach approach) {
        return DemandSchedule.arrivals(STANDARD, CITY, demand, Double.POSITIVE_INFINITY).get(approach.ordinal());
    }

    @Test void endlessArrivalsBeginWithThoseOfASingleCycle() {
        for (Approach approach : Approach.values()) {
            ArmArrivals arrivals = endless(Demand.USUAL, approach);
            for (Trip trip : trips(Demand.USUAL))
                if (trip.movement().approach() == approach) assertEquals(trip, arrivals.next());
            assertTrue(arrivals.next().arrival() >= DemandSchedule.LAST_ARRIVAL);
        }
    }

    @Test void theEndRateGoesOnAndTheSurgeDoesNotComeBack() {
        ArmArrivals arrivals = endless(everywhere(new ArmDemand(0, 0, 1200, Map.of()), new Surge(40, 70, 300)),
                Approach.NORTH);
        int laterHour = 0;
        Trip trip = arrivals.next();
        for (; trip.arrival() < 600 + 3600; trip = arrivals.next()) if (trip.arrival() >= 600) laterHour++;
        assertEquals(1200, laterHour, 180);
    }

    @Test void arrivalsThatEndDoNotKeepAnyoneSearching() {
        ArmArrivals arrivals = endless(everywhere(new ArmDemand(2, 3600, 0, Map.of()), NO_SURGE), Approach.EAST);
        int count = 0;
        for (Trip trip = arrivals.next(); trip != null; trip = arrivals.next()) {
            assertTrue(trip.arrival() < Surge.LATEST);
            count++;
        }
        assertTrue(count > 2);
        assertNull(arrivals.next());
    }

    @Test void idsStayDifferentHoweverManyArrive() {
        var ids = new HashSet<Integer>();
        for (Approach approach : Approach.values()) {
            for (int count = 0; count < 250_000; count++) ids.add(ArmArrivals.id(approach, count));
            assertTrue(ArmArrivals.id(approach, 100_000) > ArmArrivals.id(approach, 99_999), "still in order");
        }
        assertEquals(1_000_000, ids.size());
    }

    @Test void arrivalsGrowWithTheDemandAndDuringTheSurge() {
        Demand growing = everywhere(new ArmDemand(0, 0, 3600, Map.of()), NO_SURGE);
        assertTrue(2 * count(growing, trip -> trip.arrival() < 60)
                < count(growing, trip -> trip.arrival() >= 60 && trip.arrival() < 120));

        Demand surge = everywhere(new ArmDemand(0, 1200, 1200, Map.of()), new Surge(40, 70, 300));
        assertTrue(count(surge, trip -> trip.arrival() >= 40 && trip.arrival() < 70)
                > 2 * count(surge, trip -> trip.arrival() >= 80 && trip.arrival() < 110));
        assertEquals(1200 / 3600.0, surge.rate(Approach.NORTH, 39.9), 1e-9);
        assertEquals(4800 / 3600.0, surge.rate(Approach.NORTH, 40), 1e-9);
        assertEquals(1200 / 3600.0, surge.rate(Approach.NORTH, 70), 1e-9);
    }
}
