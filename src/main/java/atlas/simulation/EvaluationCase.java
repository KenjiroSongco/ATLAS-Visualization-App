package atlas.simulation;

import static atlas.simulation.ApproachTraffic.STEP;

import atlas.road.Approach;
import atlas.road.RoadGeometry;
import atlas.road.Turn;
import atlas.simulation.DemandSchedule.Source;
import atlas.simulation.DemandSchedule.Trip;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * The traffic that several policies are compared on. Its vehicles are drawn once, and every run plays exactly
 * these. Nobody arrives after the observation ends. A run then goes on until everyone has left the simulated
 * road or the deadline is reached.
 */
public final class EvaluationCase {
    /**
     * One vehicle as it arrives.
     *
     * @param arrivalSeconds since the start of the run, or 0 if it belongs to the starting queue
     * @param inboundLane counting from 0 at the centre line
     * @param outboundLane counting from 0 at the centre line
     * @param topSpeed of this driver, in metres per second
     * @param acceleration of this driver from a standstill, in metres per second squared
     * @param variant how it is drawn, which has no effect on how it drives
     * @param extraGapMetres that it leaves to the one ahead in the starting queue, on top of the usual gap
     */
    public record Arrival(int id, Approach approach, Turn turn, int inboundLane, int outboundLane, VehicleType type,
            double arrivalSeconds, double topSpeed, double acceleration, int variant, double extraGapMetres) {
        private static Arrival of(Trip trip) {
            return new Arrival(trip.id(), trip.movement().approach(), trip.movement().turn(), trip.connection().lane(),
                    trip.connection().target(), trip.type(), trip.arrival(), trip.topSpeed(), trip.acceleration(),
                    trip.variant(), trip.extraGap());
        }
    }

    private final RoadScenario scenario;
    private final int observationSeconds;
    private final int deadlineSeconds;
    private final RoadGeometry geometry;
    private final List<PhaseLane> lanes;
    /** By approach and then in the order of arrival. */
    private final List<List<Trip>> arms;

    /**
     * @param observationSeconds everyone arrives before this time
     * @param deadlineSeconds since the start of the run, not since the end of the observation
     * @throws IllegalArgumentException if there is no observation or the deadline is before its end
     */
    public EvaluationCase(RoadScenario scenario, int observationSeconds, int deadlineSeconds) {
        if (observationSeconds < 1 || deadlineSeconds < observationSeconds)
            throw new IllegalArgumentException("The deadline must not be before the end of the observation: "
                    + observationSeconds + " s, " + deadlineSeconds + " s");
        this.scenario = scenario;
        this.observationSeconds = observationSeconds;
        this.deadlineSeconds = deadlineSeconds;
        geometry = new RoadGeometry(scenario.road());
        lanes = PhaseLane.of(scenario.road(), scenario.phases());
        arms = DemandSchedule.arrivals(scenario.road(), scenario.vehicles(), scenario.demand(), observationSeconds)
                .stream().map(EvaluationCase::drawAll).toList();
    }

    private static List<Trip> drawAll(ArmArrivals arrivals) {
        List<Trip> trips = new ArrayList<>();
        for (Trip trip = arrivals.next(); trip != null; trip = arrivals.next()) trips.add(trip);
        return List.copyOf(trips);
    }

    private static Source replay(List<Trip> trips) {
        Iterator<Trip> left = trips.iterator();
        return () -> left.hasNext() ? left.next() : null;
    }

    /** Everyone who arrives, by approach and then in the order of arrival, the starting queue first. */
    public List<Arrival> arrivals() {
        return arms.stream().flatMap(List::stream).map(Arrival::of).toList();
    }

    /** A run that has not begun, which does not stop on its own. */
    EvaluationRun start(ControlPolicy policy) {
        return EvaluationRun.start(new EvaluationPlanner(scenario.phases(), lanes, policy),
                new ScenarioTraffic(geometry, arms.stream().map(EvaluationCase::replay).toList()),
                SpeedLoss.of(policy.speedLossPercent(), scenario.demand().seed()));
    }

    /** The same policy always leads to the same result. */
    public EvaluationResult run(ControlPolicy policy) {
        EvaluationRun run = start(policy);
        List<VehicleTrip> finished = new ArrayList<>();
        run.traffic().ledger().onCompletion(finished::add);
        int vehicles = arms.stream().mapToInt(List::size).sum();
        long observation = observationSeconds * TrafficSimulation.NANOS_PER_SECOND;
        long deadline = deadlineSeconds * TrafficSimulation.NANOS_PER_SECOND;
        // Both are whole numbers of steps.
        while (run.nanos() < deadline && (run.nanos() < observation || finished.size() < vehicles))
            run.advanceTo(run.nanos() + JunctionRun.STEP_NANOS);
        return new EvaluationResult(everyone(run, finished), run.steps() * STEP, run.cycles());
    }

    private List<VehicleTrip> everyone(EvaluationRun run, List<VehicleTrip> finished) {
        Map<Integer, VehicleTrip> known = new HashMap<>();
        for (VehicleTrip trip : finished) known.put(trip.id(), trip);
        int total;
        int offset = 0;
        do {
            UnfinishedPage page = run.traffic().ledger().unfinished(offset, UnfinishedPage.MOST_TRIPS);
            for (VehicleTrip trip : page.trips()) known.put(trip.id(), trip);
            total = page.total();
            offset += UnfinishedPage.MOST_TRIPS;
        } while (offset < total);

        double end = run.steps() * STEP;
        List<VehicleTrip> trips = new ArrayList<>();
        for (List<Trip> arm : arms)
            for (Trip trip : arm) {
                VehicleTrip seen = known.remove(trip.id());
                trips.add(seen == null ? notTakenOver(trip, end) : seen);
            }
        if (!known.isEmpty()) throw new IllegalStateException("Vehicles that never arrived: " + known.keySet());
        return trips;
    }

    /** The traffic takes over arrivals as a step begins, so it does not know those of the very last step. */
    private static VehicleTrip notTakenOver(Trip trip, double end) {
        return new VehicleTrip(trip.id(), trip.movement().approach(), trip.movement().turn(),
                trip.connection().lane(), trip.type(), trip.arrival(), OptionalDouble.empty(), OptionalDouble.empty(),
                end - trip.arrival(), 0, 0, 0, 0, OptionalDouble.empty());
    }
}
