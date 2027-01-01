package atlas.evaluation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.CyclePlan;
import atlas.evaluation.Pools.Pool;
import atlas.evaluation.Reduction.Status;
import atlas.road.Approach;
import atlas.road.Turn;
import atlas.simulation.EvaluatedCycle;
import atlas.simulation.VehicleTrip;
import atlas.simulation.VehicleType;
import java.util.List;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

/** The numbers of the evaluation, from trips and cycles typed in by hand. */
class EvaluationMetricsTest {
    private static final OptionalDouble NONE = OptionalDouble.empty();

    private static VehicleTrip trip(int id, OptionalDouble admitted, OptionalDouble exit, double external,
            double slow) {
        return new VehicleTrip(id, Approach.NORTH, Turn.STRAIGHT, 0, VehicleType.CAR, 0, admitted, exit, external,
                slow, slow / 2, 20, 1, exit.isPresent() ? OptionalDouble.of(20) : NONE);
    }

    private static VehicleTrip finished(int id, double external, double slow) {
        return trip(id, OptionalDouble.of(external), OptionalDouble.of(external + slow + 20), external, slow);
    }

    private static WaitSummary complete(VehicleTrip... trips) {
        return WaitSummary.of(List.of(trips), true);
    }

    @Test void e01MeansAndReductionOfTwoVehicles() {
        WaitSummary fixed = complete(finished(1, 0, 40), finished(2, 25, 35));
        WaitSummary adaptive = complete(finished(1, 10, 20), finished(2, 0, 50));
        assertEquals(OptionalDouble.of(50), fixed.meanWait());
        assertEquals(OptionalDouble.of(40), adaptive.meanWait());
        assertEquals(OptionalDouble.of(60), fixed.maxWait());
        assertEquals(OptionalDouble.of(50), adaptive.maxWait());
        assertEquals(new Reduction(Status.COMPUTED, OptionalDouble.of(20)),
                Reduction.between(fixed, adaptive, true));
        assertEquals(new Reduction(Status.COMPUTED, OptionalDouble.of(-25)),
                Reduction.between(adaptive, fixed, true), "an increase is not hidden");
    }

    @Test void e01NothingToAverageOrToCompareWith() {
        WaitSummary nobody = complete();
        assertEquals(NONE, nobody.meanWait());
        assertEquals(NONE, nobody.maxWait());
        assertEquals(Reduction.none(Status.NO_VEHICLES), Reduction.between(nobody, nobody, true));
        WaitSummary free = complete(finished(1, 0, 0));
        assertEquals(OptionalDouble.of(0), free.meanWait());
        assertEquals(Reduction.none(Status.ZERO_BASELINE),
                Reduction.between(free, complete(finished(1, 0, 5)), true));
    }

    @Test void e02ABacklogLeavesCountsButNoPercentage() {
        List<VehicleTrip> trips = List.of(finished(1, 0, 40), trip(2, OptionalDouble.of(5), NONE, 5, 30),
                trip(3, NONE, NONE, 70, 0), trip(4, NONE, NONE, 60, 0));
        WaitSummary backlog = WaitSummary.of(trips, false);
        assertEquals(List.of(4, 1, 2, 1),
                List.of(backlog.generated(), backlog.completed(), backlog.outside(), backlog.onRoad()));
        for (OptionalDouble value : List.of(backlog.totalWait(), backlog.meanWait(), backlog.maxWait(),
                backlog.meanExternal(), backlog.maxExternal(), backlog.meanSlow(), backlog.maxSlow()))
            assertEquals(NONE, value);
        WaitSummary done = complete(finished(1, 0, 1), finished(2, 0, 1), finished(3, 0, 1), finished(4, 0, 1));
        assertEquals(Reduction.none(Status.INCOMPLETE), Reduction.between(backlog, done, true));
        assertEquals(Reduction.none(Status.INCOMPLETE), Reduction.between(done, backlog, true));
    }

    @Test void thePartsOfTheWaitStaySeparate() {
        WaitSummary waits = complete(finished(1, 10, 20), finished(2, 0, 50));
        assertEquals(OptionalDouble.of(80), waits.totalWait());
        assertEquals(OptionalDouble.of(5), waits.meanExternal());
        assertEquals(OptionalDouble.of(10), waits.maxExternal());
        assertEquals(OptionalDouble.of(35), waits.meanSlow());
        assertEquals(OptionalDouble.of(50), waits.maxSlow());
    }

    @Test void onlyTheSameVehiclesAreCompared() {
        List<VehicleTrip> two = List.of(finished(1, 0, 40), finished(2, 0, 60));
        assertTrue(Reduction.matched(two, List.of(finished(1, 9, 9), finished(2, 8, 8))));
        assertFalse(Reduction.matched(two, List.of(finished(1, 0, 40))));
        assertFalse(Reduction.matched(two, List.of(finished(1, 0, 40), finished(3, 0, 60))));
        WaitSummary waits = WaitSummary.of(two, true);
        assertEquals(Reduction.none(Status.UNMATCHED), Reduction.between(waits, waits, false));
    }

    @Test void changesOfTheGreen() {
        // +5, none, -3, -2 and +4, so the directions are up, down, down and up.
        GreenChanges changes = GreenChanges.of(20, 25, 25 + 1e-12, 22, 20, 24);
        assertEquals(5, changes.changes());
        assertEquals(14 / 5.0, changes.meanAbsolute().orElseThrow(), 1e-9);
        assertEquals(5, changes.maxAbsolute().orElseThrow());
        assertEquals(3, changes.directionPairs());
        assertEquals(2, changes.reversals());
        assertEquals(2 / 3.0, changes.reversalRate().orElseThrow());
        assertEquals(new GreenChanges(0, NONE, NONE, 0, 0), GreenChanges.of(25));
        assertEquals(NONE, GreenChanges.of(25, 25, 25).reversalRate());
        assertEquals(OptionalDouble.of(0), GreenChanges.of(25, 25, 25).meanAbsolute());
    }

    private static EvaluatedCycle cycle(int index, String... reasons) {
        return new EvaluatedCycle(index, 120 * index, 120, true, new CyclePlan(List.of()), List.of(),
                List.of(reasons));
    }

    @Test void fallbacksWithAndWithoutTheFirstCycle() {
        List<EvaluatedCycle> cycles = List.of(cycle(0, "first"), cycle(1), cycle(2, "missing"), cycle(3));
        assertEquals(OptionalDouble.of(0.5), Fallbacks.of(cycles).rate());
        assertEquals(new Fallbacks(3, 1), Fallbacks.afterTheFirst(cycles));
        assertEquals(NONE, Fallbacks.afterTheFirst(List.of(cycle(0, "first"))).rate());
    }

    @Test void poolsGiveEveryVehicleTheSameWeight() {
        Pools pools = new Pools("fixed");
        pools.add("a", "fixed", complete(finished(1, 0, 100)), Reduction.BASELINE);
        pools.add("a", "d03", complete(finished(1, 0, 40)), new Reduction(Status.COMPUTED, OptionalDouble.of(60)));
        WaitSummary three = complete(finished(1, 0, 20), finished(2, 0, 20), finished(3, 0, 20));
        pools.add("b", "fixed", three, Reduction.BASELINE);
        pools.add("b", "d03", three, new Reduction(Status.COMPUTED, OptionalDouble.of(0)));
        List<Pool> all = pools.pools();
        assertEquals(List.of("a", "a", "b", "b", "all", "all"), all.stream().map(Pool::scenario).toList());
        assertEquals(OptionalDouble.of(40), all.get(4).waits().meanWait());
        assertEquals(OptionalDouble.of(25), all.get(5).waits().meanWait());
        assertEquals(37.5, all.get(5).reduction().percent().orElseThrow(), 1e-12);
        assertEquals(2, all.get(5).runs());
    }

    @Test void onePairWithoutAPercentageWithholdsThePooledOne() {
        Pools pools = new Pools("fixed");
        WaitSummary one = complete(finished(1, 0, 10));
        pools.add("a", "fixed", one, Reduction.BASELINE);
        pools.add("a", "d03", WaitSummary.of(List.of(trip(1, NONE, NONE, 10, 0)), false),
                Reduction.none(Status.INCOMPLETE));
        pools.add("b", "fixed", one, Reduction.BASELINE);
        pools.add("b", "d03", one, new Reduction(Status.COMPUTED, OptionalDouble.of(0)));
        List<Pool> all = pools.pools();
        assertEquals(Status.COMPUTED, all.get(3).reduction().status());
        assertEquals(Reduction.none(Status.INCOMPLETE), all.get(5).reduction());
        assertEquals(1, all.get(5).waits().outside());
        assertEquals(NONE, all.get(5).waits().meanWait());
    }
}
