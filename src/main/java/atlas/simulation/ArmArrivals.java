package atlas.simulation;

import atlas.road.Approach;
import atlas.road.Connection;
import atlas.road.LaneUse;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.road.Turn;
import atlas.simulation.DemandSchedule.Trip;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

/**
 * Draws the vehicles of one arm one by one, always in the same order. Each arm has random numbers of its
 * own, so what is drawn depends neither on the other arms nor on when it is asked for.
 */
final class ArmArrivals {
    private static final int IDS_PER_ARM = 100_000;
    /** How much drivers differ from what is typical for their type, up and down. */
    private static final double SPEED_SPREAD = 0.06;
    private static final double ACCELERATION_SPREAD = 0.1;
    private static final double MORE_STANDING_GAP = 0.8;

    private final List<LaneUse> lanes;
    private final VehicleMix vehicles;
    private final Demand demand;
    private final Approach approach;
    private final double until;
    private final Map<Turn, Integer> turns;
    private final Random random;
    /** How many trips each lane has so far. */
    private final int[] used;
    private int count;
    /** Of the last candidate, in seconds since the start of the run. */
    private double time;

    /** @param until nobody arrives from this many seconds on. May be infinity. */
    ArmArrivals(RoadLayout road, VehicleMix vehicles, Demand demand, Approach approach, double until) {
        this.vehicles = vehicles;
        this.demand = demand;
        this.approach = approach;
        this.until = until;
        lanes = road.arm(approach).inbound();
        turns = demand.arm(approach).turnsOn(road, approach);
        used = new int[lanes.size()];
        // Seeds that follow each other would otherwise begin with similar numbers.
        random = new Random(new SplittableRandom(demand.seed() * Approach.values().length
                + approach.ordinal()).nextLong());
    }

    /** The next vehicle, in the order of arrival, or null if there will be no more. */
    Trip next() {
        if (count < demand.arm(approach).queue()) return trip(0);
        double highest = demand.highestRate(approach);
        if (highest == 0) return null;
        // Candidates come at the highest rate, and each one stays with the chance that the real rate gives.
        while (true) {
            time += pause(highest);
            boolean overForGood = time >= Surge.LATEST && demand.arm(approach).endRate() == 0;
            if (time >= until || overForGood) return null;
            if (random.nextDouble() * highest < demand.rate(approach, time))
                return trip(Math.max(time, ApproachTraffic.STEP));
        }
    }

    private double pause(double rate) {
        return -Math.log(1 - random.nextDouble()) / rate;
    }

    private Trip trip(double arrival) {
        VehicleType type = vehicles.sample(random);
        Turn turn = turn();
        int lane = lane(turn);
        used[lane]++;
        return new Trip(id(approach, count++), arrival,
                new Connection(new Movement(approach, turn), lane, lanes.get(lane).targets().get(turn)), type,
                varied(type.topSpeed(), SPEED_SPREAD), varied(type.acceleration(), ACCELERATION_SPREAD),
                random.nextInt(Vehicle.VARIANTS), random.nextDouble() * MORE_STANDING_GAP);
    }

    /** Each arm has a block of its own. Once that is used up, the arms take turns above all blocks. */
    static int id(Approach approach, int count) {
        return count < IDS_PER_ARM ? approach.ordinal() * IDS_PER_ARM + count
                : Math.addExact(Math.multiplyExact(count, Approach.values().length), approach.ordinal());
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
