package atlas.simulation;

import atlas.road.Approach;
import atlas.road.Connection;
import atlas.road.LaneUse;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.road.Turn;
import atlas.simulation.QueueScore.Queued;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

/**
 * Every vehicle that a demand brings to a road: when it arrives, where it goes and what it is like. All of
 * this is drawn from the seed before anything moves, so it depends on nothing that happens on the road.
 *
 * <p>Each arm has random numbers of its own. Changing one arm's demand leaves the traffic of the others
 * as it was.
 *
 * @param trips by arm and then in the order of arrival. Unmodifiable.
 */
record DemandSchedule(List<Trip> trips) {
    /**
     * Arrivals are planned up to this many seconds. Longer than the cycle, because overruns make a run
     * longer than its plan.
     */
    static final int LAST_ARRIVAL = 300;

    private static final int IDS_PER_ARM = 100_000;
    /** How much drivers differ from what is typical for their type, up and down. */
    private static final double SPEED_SPREAD = 0.06;
    private static final double ACCELERATION_SPREAD = 0.1;
    private static final double MORE_STANDING_GAP = 0.8;

    /**
     * One vehicle.
     *
     * @param arrival in seconds, or 0 if it waits at the start
     * @param connection the lanes it uses, which permit its turn
     * @param extraGap metres that it leaves to the vehicle ahead at the start, on top of the usual gap
     */
    record Trip(int id, double arrival, Connection connection, VehicleType type, double topSpeed,
            double acceleration, int variant, double extraGap) {
        Movement movement() {
            return connection.movement();
        }

        boolean waitsAtStart() {
            return arrival == 0;
        }
    }

    DemandSchedule {
        trips = List.copyOf(trips);
    }

    /** @param demand without problems on the road */
    static DemandSchedule of(RoadLayout road, VehicleMix vehicles, Demand demand) {
        List<Trip> trips = new ArrayList<>();
        for (Approach approach : Approach.values()) new Arm(road, vehicles, demand, approach).addTo(trips);
        return new DemandSchedule(trips);
    }

    /** Who waits in each inbound lane at the start, front to back, whether or not all fit on the road. */
    List<List<Queued>> queues(RoadLayout road) {
        List<List<Queued>> lanes = new ArrayList<>();
        for (Approach approach : Approach.values())
            for (int i = 0; i < road.arm(approach).inboundLanes(); i++) {
                int lane = i;
                // Every exit is open at the start.
                lanes.add(trips.stream().filter(Trip::waitsAtStart)
                        .filter(trip -> trip.movement().approach() == approach && trip.connection().lane() == lane)
                        .map(trip -> new Queued(trip.id(), trip.movement(), false)).toList());
            }
        return lanes;
    }

    /** Draws the vehicles of one arm, always in the same order. */
    private static final class Arm {
        private final List<LaneUse> lanes;
        private final VehicleMix vehicles;
        private final Demand demand;
        private final Approach approach;
        private final Map<Turn, Integer> turns;
        private final Random random;
        /** How many trips each lane has so far. */
        private final int[] used;
        private int count;

        Arm(RoadLayout road, VehicleMix vehicles, Demand demand, Approach approach) {
            this.vehicles = vehicles;
            this.demand = demand;
            this.approach = approach;
            lanes = road.arm(approach).inbound();
            turns = demand.arm(approach).turnsOn(road, approach);
            used = new int[lanes.size()];
            // Seeds that follow each other would otherwise begin with similar numbers.
            random = new Random(new SplittableRandom(demand.seed() * Approach.values().length
                    + approach.ordinal()).nextLong());
        }

        void addTo(List<Trip> trips) {
            for (int i = 0; i < demand.arm(approach).queue(); i++) trips.add(trip(0));
            double highest = demand.highestRate(approach);
            if (highest == 0) return;
            // Candidates come at the highest rate, and each one stays with the chance that the real rate gives.
            for (double time = pause(highest); time < LAST_ARRIVAL; time += pause(highest))
                if (random.nextDouble() * highest < demand.rate(approach, time))
                    trips.add(trip(Math.max(time, ApproachTraffic.STEP)));
        }

        private double pause(double rate) {
            return -Math.log(1 - random.nextDouble()) / rate;
        }

        private Trip trip(double arrival) {
            VehicleType type = vehicles.sample(random);
            Turn turn = turn();
            int lane = lane(turn);
            used[lane]++;
            return new Trip(approach.ordinal() * IDS_PER_ARM + count++, arrival,
                    new Connection(new Movement(approach, turn), lane, lanes.get(lane).targets().get(turn)), type,
                    varied(type.topSpeed(), SPEED_SPREAD), varied(type.acceleration(), ACCELERATION_SPREAD),
                    random.nextInt(Vehicle.VARIANTS), random.nextDouble() * MORE_STANDING_GAP);
        }

        private double varied(double typical, double spread) {
            return typical * (1 - spread + 2 * spread * random.nextDouble());
        }

        private Turn turn() {
            int drawn = random.nextInt(ArmDemand.TOTAL);
            for (Map.Entry<Turn, Integer> entry : turns.entrySet()) {
                drawn -= entry.getValue();
                if (drawn < 0) return entry.getKey();
            }
            throw new IllegalStateException("The turn shares from " + approach + " do not add up");
        }

        /** Of the lanes that permit the turn, one that has been chosen the least so far. */
        private int lane(Turn turn) {
            List<Integer> permitted = IntStream.range(0, lanes.size())
                    .filter(lane -> lanes.get(lane).targets().containsKey(turn)).boxed().toList();
            int least = permitted.stream().mapToInt(lane -> used[lane]).min().orElseThrow(
                    () -> new IllegalStateException("No lane from " + approach + " permits " + turn));
            List<Integer> free = permitted.stream().filter(lane -> used[lane] == least).toList();
            return free.get((int) (random.nextDouble() * free.size()));
        }
    }
}
