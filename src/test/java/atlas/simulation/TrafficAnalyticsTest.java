package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.ConnectionPath;
import atlas.road.RoadGeometry;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import atlas.simulation.DemandSchedule.Trip;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.RunEvent.Kind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** What is recorded of a run, against the vehicles that are shown and numbers worked out by hand. */
class TrafficAnalyticsTest {
    private static final double STEP = ApproachTraffic.STEP;
    private static final long STEP_NANOS = JunctionRun.STEP_NANOS;
    private static final int STEPS_PER_SECOND = TrafficSimulation.STEPS_PER_SECOND;
    private static final long SECOND = TrafficSimulation.NANOS_PER_SECOND;
    /** Never a whole number of simulation steps. */
    private static final long FRAME = 16_666_667;
    private static final double SLOW = 5 / 3.6;

    private static final Demand NOBODY = everywhere(new ArmDemand(0, 0, 0, Map.of()));
    private static final Demand FLOOD = everywhere(
            new ArmDemand(ArmDemand.MAX_QUEUE, ArmDemand.MAX_RATE, ArmDemand.MAX_RATE, Map.of()));

    private static Demand everywhere(ArmDemand arm) {
        return new Demand(Map.of(Approach.NORTH, arm, Approach.EAST, arm, Approach.SOUTH, arm, Approach.WEST, arm),
                new Surge(0, 1, 0), 7);
    }

    private static RoadScenario residential(Demand demand) {
        return ScenarioDraft.of(RoadPreset.RESIDENTIAL.layout()).withDemand(demand).build();
    }

    private static RoadScenario oneFromTheNorth(Turn turn) {
        return residential(NOBODY.withArm(Approach.NORTH, arm -> new ArmDemand(1, 0, 0, Map.of(turn, 100))));
    }

    private static RoadScenario mixed(long seed) {
        return ScenarioDraft.of(RoadPreset.STANDARD_URBAN.layout()).withVehicles(VehiclePreset.CITY_STREETS.mix())
                .withDemand(Demand.USUAL.withSeed(seed)).build();
    }

    private static TrafficAnalytics analytics(DemoPlayback playback) {
        return playback.analytics().orElseThrow();
    }

    private static void assertReconciled(TrafficAnalytics analytics, String what) {
        List<TrafficTotals> all = new ArrayList<>(analytics.approaches().values());
        assertEquals(analytics.all().generated(), all.stream().mapToLong(TrafficTotals::generated).sum(), what);
        all.add(analytics.all());
        for (TrafficTotals totals : all)
            assertEquals(totals.generated(), totals.waitingOutside() + totals.onRoad() + totals.completed(), what);
    }

    private static void assertSameRecord(DemoPlayback expected, DemoPlayback actual, String what) {
        assertEquals(expected.analytics(), actual.analytics(), what);
        assertEquals(expected.unfinished(0, 200), actual.unfinished(0, 200), what);
        assertEquals(expected.recentTrips(), actual.recentTrips(), what);
        assertEquals(expected.events(), actual.events(), what);
        assertEquals(expected.explanation(), actual.explanation(), what);
    }

    // M5.8-A01: demand under load

    /** Counts everything again from the vehicles that are shown and a second copy of the arrivals. */
    @ParameterizedTest
    @EnumSource(CycleMode.class)
    void everythingIsAccountedForUnderLoad(CycleMode mode) {
        RoadScenario scenario = residential(FLOOD);
        DemoPlayback playback = scenario.playback(mode);
        List<ArmArrivals> sources = DemandSchedule.arrivals(scenario.road(), scenario.vehicles(),
                scenario.demand(), Double.POSITIVE_INFINITY);
        Trip[] next = sources.stream().map(ArmArrivals::next).toArray(Trip[]::new);
        Map<Integer, Double> arrivals = new HashMap<>();
        Map<Integer, Double> outside = new HashMap<>();
        Map<Integer, Double> speeds = new HashMap<>();
        takeArrivals(sources, next, 0, arrivals, outside);
        for (Vehicle vehicle : playback.vehicles()) {
            outside.remove(vehicle.id());
            speeds.put(vehicle.id(), 0.0);
        }
        double waited = 0;
        double travelled = 0;
        long completed = 0;
        long slow = 0;
        long stopped = 0;
        long stops = 0;
        TrafficTotals start = analytics(playback).all();
        assertEquals(4 * ArmDemand.MAX_QUEUE, start.generated());
        assertEquals(outside.size(), start.waitingOutside());
        assertEquals(speeds.size(), start.stoppedNow());
        assertEquals(0, start.externalWaitSeconds());

        playback.play();
        for (int step = 1; step <= 130 * STEPS_PER_SECOND && playback.state() == State.PLAYING; step++) {
            double before = (step - 1) * STEP;
            double now = step * STEP;
            takeArrivals(sources, next, before, arrivals, outside);
            playback.advance(STEP_NANOS);
            Map<Integer, Double> moved = new HashMap<>();
            int slowNow = 0;
            for (Vehicle vehicle : playback.vehicles()) {
                moved.put(vehicle.id(), vehicle.speed());
                Double earlier = speeds.remove(vehicle.id());
                if (earlier == null) waited += before - outside.remove(vehicle.id());
                if (vehicle.speed() <= SLOW) slowNow++;
                if (vehicle.speed() > 0) continue;
                stopped++;
                if (earlier == null || earlier > 0) stops++;
            }
            slow += slowNow;
            for (int id : speeds.keySet()) { // those who are gone
                completed++;
                travelled += now - arrivals.get(id);
            }
            speeds = moved;

            if (step % STEPS_PER_SECOND != 0 && playback.state() == State.PLAYING) continue;
            String what = mode + " at " + now;
            TrafficAnalytics analytics = analytics(playback);
            TrafficTotals all = analytics.all();
            assertReconciled(analytics, what);
            assertEquals(now, analytics.seconds(), what);
            assertEquals(arrivals.size(), all.generated(), what);
            assertEquals(outside.size(), all.waitingOutside(), what);
            assertEquals(playback.waitingOutside(), all.waitingOutside(), what);
            assertEquals(speeds.size(), all.onRoad(), what);
            assertEquals(completed, all.completed(), what);
            assertEquals(slowNow, all.slowNow(), what);
            assertEquals(outside.size() + slowNow, all.queuedNow(), what);
            assertEquals(slow * STEP, all.slowSeconds(), what);
            assertEquals(stopped * STEP, all.stoppedSeconds(), what);
            assertEquals(stops, all.stops(), what);
            double open = outside.values().stream().mapToDouble(arrival -> now - arrival).sum();
            assertEquals(waited + open, all.externalWaitSeconds(), 1e-6, what);
            assertEquals((waited + open) / arrivals.size(), all.meanExternalWaitSeconds().orElseThrow(), 1e-6, what);
            assertEquals(travelled, all.completedTravelSeconds(), 1e-6, what);
            assertEquals(completed * 3600 / now, analytics.throughputPerHour().orElseThrow(), 1e-9, what);
        }
        assertTrue(completed > 20 && stops > 20 && waited > 0 && !outside.isEmpty(), "there was load");
    }

    private static void takeArrivals(List<ArmArrivals> sources, Trip[] next, double until,
            Map<Integer, Double> arrivals, Map<Integer, Double> outside) {
        for (int arm = 0; arm < next.length; arm++)
            for (; next[arm].arrival() <= until; next[arm] = sources.get(arm).next()) {
                arrivals.put(next[arm].id(), next[arm].arrival());
                outside.put(next[arm].id(), next[arm].arrival());
            }
    }

    @ParameterizedTest
    @EnumSource(CycleMode.class)
    void anEmptyRoadHasNoNumbersInsteadOfZeros(CycleMode mode) {
        DemoPlayback playback = residential(NOBODY).playback(mode);
        assertEquals(OptionalDouble.empty(), analytics(playback).throughputPerHour());
        playback.play();
        playback.advance(10 * SECOND);
        TrafficAnalytics analytics = analytics(playback);
        assertEquals(new TrafficTotals(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), analytics.all());
        assertEquals(OptionalDouble.of(0), analytics.throughputPerHour());
        assertEquals(OptionalDouble.empty(), analytics.all().meanExternalWaitSeconds());
        assertEquals(OptionalDouble.empty(), analytics.all().meanTravelSeconds());
        assertEquals(OptionalDouble.empty(), analytics.all().meanDelaySeconds());
        assertEquals(new TripSample(0, true, OptionalDouble.empty(), OptionalDouble.empty(),
                OptionalDouble.empty(), OptionalDouble.empty()), analytics.sample());
        assertEquals(0, playback.unfinished(0, 10).total());
    }

    @Test void theDemonstrationsKeepNoRecord() {
        for (DemoPlayback playback : List.of(T12Demo.playback(), AdvancedDemo.playback())) {
            playback.stepSecond();
            assertEquals(Optional.empty(), playback.analytics());
            assertEquals(Optional.empty(), playback.explanation());
            assertEquals(List.of(), playback.events());
            assertEquals(List.of(), playback.recentTrips());
            assertEquals(0, playback.unfinished(0, 10).total());
        }
    }

    // Times of single vehicles

    private static VehicleTrip onlyTrip(RoadScenario scenario, CycleMode mode) {
        DemoPlayback playback = scenario.playback(mode);
        for (int i = 0; i < 100 && playback.recentTrips().isEmpty(); i++) playback.stepSecond();
        assertEquals(1, playback.recentTrips().size());
        VehicleTrip trip = playback.recentTrips().getFirst();
        TrafficAnalytics analytics = analytics(playback);
        assertEquals(1, analytics.all().completed());
        assertEquals(analytics.all(), analytics.approaches().get(Approach.NORTH));
        assertEquals(trip.elapsedSeconds(), analytics.sample().travelP50().orElseThrow());
        assertEquals(trip.delaySeconds(), analytics.sample().delayP95());
        assertEquals(trip.delaySeconds(), analytics.all().meanDelaySeconds());
        assertEquals(0, playback.unfinished(0, 10).total());
        return trip;
    }

    @ParameterizedTest
    @EnumSource(CycleMode.class)
    void whoeverStartsOnGreenWithoutTrafficHasNoDelay(CycleMode mode) {
        RoadScenario scenario = oneFromTheNorth(Turn.STRAIGHT);
        ScenarioCar car = new ScenarioRuns(scenario).get().traffic().cars().getFirst();
        VehicleTrip trip = onlyTrip(scenario, mode);
        assertEquals(car.id, trip.id());
        assertEquals(VehicleType.CAR, trip.type());
        assertEquals(Turn.STRAIGHT, trip.turn());
        assertEquals(OptionalDouble.of(0), trip.delaySeconds());
        assertEquals(0, trip.externalWaitSeconds());
        assertEquals(0, trip.stoppedSeconds());
        assertEquals(0, trip.stops());
        // It pulls away almost evenly, so it is slow until speed / acceleration.
        assertEquals(SLOW / car.acceleration, trip.slowSeconds(), 2 * STEP);
        assertEquals(trip.exitSeconds().orElseThrow(), trip.slowSeconds() + trip.movingSeconds());
    }

    /** The first phase has nobody and gets its minimum of 15 s, and its clearance takes 5 s. */
    @ParameterizedTest
    @EnumSource(CycleMode.class)
    void whoeverWaitsForTheSecondPhaseIsDelayedByExactlyThat(CycleMode mode) {
        VehicleTrip trip = onlyTrip(oneFromTheNorth(Turn.LEFT), mode);
        assertEquals(Turn.LEFT, trip.turn());
        assertEquals(20, trip.stoppedSeconds());
        assertEquals(20, trip.delaySeconds().orElseThrow());
        assertEquals(0, trip.stops(), "it stood already");
        assertEquals(0, trip.externalWaitSeconds());
    }

    @Test void theUnimpededTimeOfAnArrivalIsDistanceBySpeed() {
        ScenarioCar car = new ScenarioRuns(oneFromTheNorth(Turn.STRAIGHT)).get().traffic().cars().getFirst();
        assertTrue(Double.isInfinite(car.path.minRadius()));
        double seconds = (300 + car.length) / car.topSpeed;
        double front = car.front;
        assertEquals(seconds, car.unimpededSteps(ApproachTraffic.ENTRY, car.topSpeed) * STEP, 2 * STEP);
        assertEquals(front, car.front);
    }

    @Test void theUnimpededTimeOfATurnIncludesSlowingDown() {
        ScenarioCar car = new ScenarioRuns(oneFromTheNorth(Turn.LEFT)).get().traffic().cars().getFirst();
        double atTopSpeed = (car.path.positionAtExit(ApproachTraffic.EXIT) + car.length - ApproachTraffic.ENTRY)
                / car.topSpeed;
        assertTrue(car.unimpededSteps(ApproachTraffic.ENTRY, car.topSpeed) * STEP > atTopSpeed + 0.5);
    }

    @Test void nobodyIsFasterThanUnimpeded() {
        DemoPlayback playback = mixed(3).playback(CycleMode.ADAPTIVE);
        playback.play();
        playback.advance(400 * SECOND);
        assertTrue(playback.recentTrips().size() > 50);
        for (VehicleTrip trip : playback.recentTrips()) {
            assertTrue(trip.delaySeconds().orElseThrow() >= -STEP, trip.toString());
            assertTrue(trip.stoppedSeconds() <= trip.slowSeconds());
            assertEquals(trip.exitSeconds().orElseThrow() - trip.arrivalSeconds(), trip.elapsedSeconds(), 1e-9);
        }
    }

    @Test void percentilesAreTimesOfRealVehiclesByNearestRank() {
        double[] hundred = IntStream.rangeClosed(1, 100).asDoubleStream().toArray();
        assertEquals(OptionalDouble.of(50), TripSample.percentile(50, hundred));
        assertEquals(OptionalDouble.of(95), TripSample.percentile(95, hundred));
        double[] twenty = IntStream.rangeClosed(1, 20).asDoubleStream().toArray();
        assertEquals(OptionalDouble.of(19), TripSample.percentile(95, twenty));
        assertEquals(OptionalDouble.of(2), TripSample.percentile(50, 1, 2, 3, 4));
        assertEquals(OptionalDouble.of(4), TripSample.percentile(95, 1, 2, 3, 4));
        assertEquals(OptionalDouble.of(7), TripSample.percentile(50, 7));
        assertEquals(OptionalDouble.empty(), TripSample.percentile(50));
    }

    // M5.8-A03: unfinished vehicles and overruns

    @Test void everyoneUnfinishedCanBePagedThrough() {
        DemoPlayback playback = residential(FLOOD).playback(CycleMode.FIXED);
        playback.play();
        playback.advance(100 * SECOND);
        TrafficAnalytics analytics = analytics(playback);
        List<VehicleTrip> trips = new ArrayList<>();
        UnfinishedPage page;
        do {
            page = playback.unfinished(trips.size(), 50);
            assertEquals(analytics.nanos(), page.nanos());
            assertEquals(analytics.all().unfinished(), page.total());
            assertEquals(trips.size(), page.offset());
            trips.addAll(page.trips());
        } while (!page.trips().isEmpty());
        assertEquals(page.total(), trips.size());
        assertTrue(trips.size() > 200);
        assertEquals(analytics.all().waitingOutside(), trips.stream().filter(VehicleTrip::waitingOutside).count());

        Set<Integer> ids = new HashSet<>();
        for (VehicleTrip trip : trips) {
            assertTrue(ids.add(trip.id()));
            assertFalse(trip.finished());
            assertEquals(OptionalDouble.empty(), trip.delaySeconds(), "not known yet");
            assertEquals(OptionalDouble.empty(), trip.unimpededSeconds());
            assertTrue(trip.arrivalSeconds() <= 100, "nobody from the future");
            assertEquals(100 - trip.arrivalSeconds(), trip.elapsedSeconds(), 1e-9, "no time is counted twice");
            if (trip.waitingOutside()) assertEquals(0, trip.slowSeconds() + trip.movingSeconds());
        }
        assertTrue(analytics.sample().wholeRun());
        List<VehicleTrip> everyone = new ArrayList<>(playback.recentTrips());
        assertEquals(analytics.all().completed(), everyone.size());
        everyone.addAll(trips);
        TrafficTotals all = analytics.all();
        assertEquals(everyone.stream().mapToDouble(VehicleTrip::externalWaitSeconds).sum(),
                all.externalWaitSeconds(), 1e-6);
        assertEquals(everyone.stream().mapToDouble(VehicleTrip::slowSeconds).sum(), all.slowSeconds(), 1e-6);
        assertEquals(everyone.stream().mapToDouble(VehicleTrip::movingSeconds).sum(), all.movingSeconds(), 1e-6);
        assertEquals(everyone.stream().mapToLong(VehicleTrip::stops).sum(), all.stops());

        for (int[] bad : new int[][] {{-1, 10}, {0, -1}, {0, UnfinishedPage.MOST_TRIPS + 1}})
            assertThrows(IllegalArgumentException.class, () -> playback.unfinished(bad[0], bad[1]));
    }

    @Test void theEndOfASingleCycleLeavesTheUnfinishedOutOfTheTripTimes() {
        DemoPlayback playback = residential(FLOOD).playback();
        for (int i = 0; i < 4; i++) playback.nextPhase();
        assertEquals(State.COMPLETE, playback.state());
        TrafficAnalytics analytics = analytics(playback);
        assertEquals(playback.nanos(), analytics.nanos());
        assertReconciled(analytics, "at the end");
        assertTrue(analytics.all().unfinished() > 0);
        assertEquals(analytics.all().completed(), analytics.sample().trips());
        assertEquals(List.of(new RunEvent(Kind.CYCLE, 0, Optional.empty(), 0, playback.seconds(), false, List.of())),
                playback.events().stream().filter(event -> event.kind() == Kind.CYCLE).toList());
        playback.play();
        assertEquals(0, analytics(playback).nanos(), "it starts again");
        assertEquals(0, analytics(playback).all().completed());
    }

    @Test void everyHeldClearanceIsAnEvent() {
        // Too slow to cross this wide junction during a clearance.
        var run = new ScenarioRuns(ScenarioDraft.of(RoadPreset.DEDICATED_TURNS.layout()).withDemand(FLOOD)
                .withVehicles(new VehicleMix(Map.of(VehicleType.BICYCLE, 100))).build()).adaptive();
        List<RunEvent> expected = new ArrayList<>();
        double heldSince = 0;
        double[] held = new double[3];
        double[] realized = new double[3];
        while (run.cycleIndex() < 3) {
            boolean holding = run.holding();
            String phase = run.signal().phase().label();
            int cycle = run.cycleIndex();
            run.advanceTo(run.nanos() + STEP_NANOS);
            double now = run.steps() * STEP;
            if (!holding && run.holding()) heldSince = now;
            if (holding && !run.holding()) {
                expected.add(new RunEvent(Kind.CLEARANCE_OVERRUN, cycle, Optional.of(phase), heldSince,
                        now - heldSince, false, List.of()));
                held[cycle] += now - heldSince;
            }
            if (run.cycleIndex() > cycle) realized[cycle] = run.previousCycle().orElseThrow().realizedSeconds();
        }
        assertFalse(expected.isEmpty());
        assertEquals(expected, run.events().stream().filter(event -> event.kind() == Kind.CLEARANCE_OVERRUN).toList());
        for (int cycle = 0; cycle < 3; cycle++)
            assertEquals(realized[cycle] - 120, held[cycle], STEP + 1e-6, "cycle " + cycle);
        List<RunEvent> cycles = run.events().stream().filter(event -> event.kind() == Kind.CYCLE).toList();
        assertEquals(4, cycles.size());
        for (int cycle = 0; cycle < 3; cycle++) {
            assertEquals(realized[cycle], cycles.get(cycle).durationSeconds());
            assertEquals(cycles.get(cycle).endSeconds(), cycles.get(cycle + 1).startSeconds());
        }
    }

    @Test void aHoldAtTheVeryEndIsRecordedBeforeTheNextCycle() {
        var run = new ScenarioRuns(oneFromTheNorth(Turn.STRAIGHT)).adaptive();
        ScenarioCar car = run.traffic().cars().getFirst();
        double stopLine = car.path.stopLinePosition();
        run.traffic().blockExit(Approach.SOUTH, stopLine + 3); // it can never leave
        run.advanceTo(119 * SECOND);
        car.place(stopLine + 1, 0); // as if it had entered and got stuck
        car.going = true;
        String last = run.plan().intervals().getLast().label();
        long end = 7822; // steps, which are 122.21875 s
        run.advanceTo((end - 1) * STEP_NANOS);
        assertEquals(new RunEvent(Kind.CLEARANCE_OVERRUN, 0, Optional.of(last), 120, 2.203125, true, List.of()),
                run.events().getLast());
        car.cleared = true;
        run.advanceTo(end * STEP_NANOS);
        assertEquals(1, run.cycleIndex());
        assertEquals(List.of(
                new RunEvent(Kind.CYCLE, 0, Optional.empty(), 0, 122.21875, false, List.of()),
                new RunEvent(Kind.FALLBACK, 0, Optional.empty(), 0, 122.21875, false,
                        List.of("no previous complete cycle")),
                new RunEvent(Kind.CLEARANCE_OVERRUN, 0, Optional.of(last), 120, 2.21875, false, List.of()),
                new RunEvent(Kind.CYCLE, 1, Optional.empty(), 122.21875, 0, true, List.of())), run.events());
    }

    // Playback

    @Test void aPartOfAStepTellsNothingNew() {
        DemoPlayback whole = mixed(5).playback(CycleMode.ADAPTIVE);
        DemoPlayback parts = mixed(5).playback(CycleMode.ADAPTIVE);
        whole.play();
        parts.play();
        long part = STEP_NANOS / 3;
        for (int step = 1; step <= 40 * STEPS_PER_SECOND; step++) {
            parts.advance(part);
            assertSameRecord(whole, parts, "during step " + step);
            assertEquals((step - 1) * STEP_NANOS, analytics(parts).nanos());
            parts.advance(STEP_NANOS - part);
            whole.advance(STEP_NANOS);
            assertEquals(whole.analytics(), parts.analytics(), "after step " + step);
            assertSame(analytics(parts), analytics(parts), "made once per step");
        }
    }

    @ParameterizedTest
    @EnumSource(CycleMode.class)
    void speedAndFrameRateMakeNoDifference(CycleMode mode) {
        DemoPlayback slow = mixed(5).playback(mode);
        DemoPlayback fast = mixed(5).playback(mode);
        while (fast.speed() != 4) fast.cycleSpeed();
        slow.play();
        fast.play();
        while (fast.seconds() < 260 && fast.state() == State.PLAYING) {
            for (int i = 0; i < 4; i++) slow.advance(FRAME);
            fast.advance(FRAME);
            assertEquals(fast.analytics(), slow.analytics(), mode + " at " + fast.seconds());
        }
        assertSameRecord(fast, slow, mode + " at the end");
    }

    @Test void aPauseKeepsTheRecordAndARestartBeginsANewOne() {
        DemoPlayback playback = mixed(4).playback(CycleMode.ADAPTIVE);
        playback.play();
        playback.advance(130 * SECOND);
        playback.pause();
        TrafficAnalytics paused = analytics(playback);
        List<RunEvent> events = playback.events();
        playback.advance(5 * SECOND);
        assertEquals(paused, analytics(playback));
        playback.restart();
        assertSameRecord(mixed(4).playback(CycleMode.ADAPTIVE), playback, "restarted");
        assertEquals(0, analytics(playback).nanos());
        playback.play();
        playback.advance(130 * SECOND);
        assertEquals(paused, analytics(playback));
        assertEquals(events, playback.events());
    }

    @ParameterizedTest
    @EnumSource(value = CycleMode.class, names = {"FIXED", "ADAPTIVE"})
    void theRecordGoesOnOverManyCycles(CycleMode mode) {
        DemoPlayback playback = mixed(6).playback(mode);
        playback.play();
        TrafficTotals before = analytics(playback).all();
        for (int i = 1; i <= 120; i++) {
            playback.advance(10 * SECOND);
            TrafficAnalytics analytics = analytics(playback);
            TrafficTotals all = analytics.all();
            assertReconciled(analytics, mode + " at " + analytics.seconds());
            assertTrue(all.generated() >= before.generated() && all.completed() >= before.completed()
                    && all.stops() >= before.stops() && all.slowSeconds() >= before.slowSeconds());
            before = all;
        }
        assertTrue(playback.cycleIndex() >= 8);
        assertTrue(before.completed() > 200);
        assertEquals(playback.cycleIndex() + 1,
                playback.events().stream().filter(event -> event.kind() == Kind.CYCLE).count());
        assertEquals(mode == CycleMode.ADAPTIVE,
                playback.events().stream().anyMatch(event -> event.kind() == Kind.FALLBACK));
    }

    // Bounds

    @Test void onlyTheLatestEventsAreKept() {
        EventLog log = new EventLog();
        for (int cycle = 0; cycle < 500; cycle++) {
            log.cycleStarted(cycle, 120 * cycle, List.of());
            log.cycleEnded(120 * (cycle + 1));
        }
        log.cycleStarted(500, 60_000, List.of("a reason"));
        List<RunEvent> events = log.events(60_010);
        assertEquals(EventLog.MOST_EVENTS, events.size());
        assertEquals(new RunEvent(Kind.FALLBACK, 500, Optional.empty(), 60_000, 10, true, List.of("a reason")),
                events.getLast());
        assertEquals(302, events.getFirst().cycle());
    }

    @Test void theSampleHasOnlyTheLatestTripsAndSaysSo() {
        RoadScenario scenario = residential(FLOOD);
        RoadGeometry geometry = new RoadGeometry(scenario.road());
        List<Trip> trips = new ScenarioRuns(scenario).schedule().trips();
        int count = TripSample.MOST_TRIPS + 10;
        assertTrue(trips.size() >= count);
        TrafficLedger ledger = new TrafficLedger();
        ledger.start();
        for (int i = 0; i < count; i++) {
            ConnectionPath path = geometry.path(trips.get(i).connection());
            ScenarioCar car = new ScenarioCar(trips.get(i), path);
            ledger.arrived(car);
            car.place(path.positionAtExit(ApproachTraffic.EXIT) + car.length + 1, car.topSpeed);
            car.cleared = true;
            ledger.admitted(car);
            ledger.stepEnded(DemandSchedule.LAST_ARRIVAL + (i + 1) * STEP);
            if (i == TripSample.MOST_TRIPS - 1) assertTrue(ledger.analytics().sample().wholeRun());
        }
        TrafficAnalytics analytics = ledger.analytics();
        assertEquals(count, analytics.all().completed());
        assertEquals(TripSample.MOST_TRIPS, analytics.sample().trips());
        assertFalse(analytics.sample().wholeRun());
        assertEquals(trips.subList(10, count).stream().map(Trip::id).toList(),
                ledger.recentTrips().stream().map(VehicleTrip::id).toList());
    }
}
