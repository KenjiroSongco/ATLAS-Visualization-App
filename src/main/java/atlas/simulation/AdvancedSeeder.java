package atlas.simulation;

import atlas.CyclePlan;
import atlas.ScoredPhase;
import atlas.TimingConfig;
import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.Turn;
import atlas.simulation.QueueScore.Queued;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Makes up the traffic of the advanced demonstration, and from the cars that wait at the start derives
 * the plan. The same seed always gives the same run. The numbers are illustrative, not measured.
 *
 * <p>The traffic is chosen so that there is something to see with every seed: queues for all four
 * phases, one car per arm that starts in the wrong lane, and one very slow car that sets out so as to
 * reach the stop line shortly before the first green ends. That is all that is arranged. Whether and when
 * anyone changes lane, enters or holds up the signals follows from how the cars drive.
 */
final class AdvancedSeeder {
    private static final double LEAST_TOP_SPEED = 9.5;
    private static final double MOST_TOP_SPEED = 11;
    private static final double MORE_STANDING_GAP = 0.8;
    private static final double LEFT_SHARE_OF_INNER_LANE = 0.4;

    /** Where the car in the wrong lane starts, and where its driver begins to look for a gap. */
    private static final double APPROACHING_AT = -66;
    private static final double APPROACHING_SPREAD = 8;
    private static final double APPROACHING_MOVES_OVER_AT = -54;

    private static final double SLOW_SPEED = 3.6;
    private static final double SLOW_BEFORE_GREEN_ENDS = 1.2;
    private static final Approach SLOW_APPROACH = Approach.NORTH;
    /** Nobody arrives this shortly before the slow car, so that it can set out on time. */
    private static final double SLOW_HEADWAY = 4;

    /** Shared out evenly over all lanes. */
    private static final double ARRIVALS_PER_SECOND = 0.5;
    private static final double MIN_SECONDS_BETWEEN_ARRIVALS = 2.5;
    private static final double TURNING_SHARE = 0.3;
    private static final double WRONG_LANE_SHARE = 0.12;

    private final IntersectionGeometry geometry;
    private final int outerLane;
    private final Random random;
    private final List<AdvancedCar> cars = new ArrayList<>();

    private AdvancedSeeder(IntersectionGeometry geometry, long seed) {
        this.geometry = geometry;
        outerLane = geometry.inboundLanes() - 1;
        random = new Random(seed);
    }

    /** @param groups the phases in order. The first must let cars from the north go straight on. */
    static AdvancedRun run(IntersectionGeometry geometry, List<SignalGroup> groups, long seed) {
        var seeder = new AdvancedSeeder(geometry, seed);
        CyclePlan plan = CyclePlan.from(score(groups, seeder.addQueues()), TimingConfig.DEFAULT);
        for (Approach approach : Approach.values()) seeder.addApproaching(approach);
        AdvancedCar slow = seeder.addSlowCar(plan.intervals().getFirst().greenEnd());
        seeder.addArrivals(plan.cycleSeconds(), slow);
        return new AdvancedRun(plan, groups, new AdvancedTraffic(geometry, seeder.cars));
    }

    /** Decision O-03, applied to the cars that really wait. */
    private static List<ScoredPhase> score(List<SignalGroup> groups, List<List<Queued>> lanes) {
        return groups.stream().map(group ->
                new ScoredPhase(group.label(), QueueScore.of(group, lanes))).toList();
    }

    private AdvancedCar add(double arrival, double leastSpeed, double mostSpeed,
            Approach approach, int lane, Turn turn, double moveOverAt) {
        var car = new AdvancedCar(cars.size(), arrival, random, leastSpeed, mostSpeed,
                geometry, approach, lane, turn, moveOverAt);
        cars.add(car);
        return car;
    }

    private static boolean northSouth(Approach approach) {
        return approach.outward().x() == 0;
    }

    /** Of two opposing arms, a left turn is first in the inner lane on one and not on the other. */
    private List<List<Queued>> addQueues() {
        boolean northTurnsFirst = random.nextBoolean();
        boolean eastTurnsFirst = random.nextBoolean();
        List<List<Queued>> lanes = new ArrayList<>();
        for (Approach approach : Approach.values()) {
            boolean firstOfPair = approach == Approach.NORTH || approach == Approach.EAST;
            boolean turnsFirst = firstOfPair == (northSouth(approach) ? northTurnsFirst : eastTurnsFirst);
            for (int lane = 0; lane <= outerLane; lane++) lanes.add(addQueue(approach, lane, turnsFirst));
        }
        return lanes;
    }

    private List<Queued> addQueue(Approach approach, int lane, boolean leftFirst) {
        int waiting = (northSouth(approach) ? 3 : 1) + random.nextInt(2);
        int turnsRight = random.nextInt(waiting);
        double front = ApproachTraffic.stopAt(geometry);
        List<Queued> queue = new ArrayList<>();
        for (int i = 0; i < waiting; i++) {
            boolean left = i == 0 ? leftFirst : random.nextDouble() < LEFT_SHARE_OF_INNER_LANE;
            Turn turn = Turn.STRAIGHT;
            if (lane == 0 && left) turn = Turn.LEFT;
            if (lane == outerLane && i == turnsRight) turn = Turn.RIGHT;
            AdvancedCar car = add(0, LEAST_TOP_SPEED, MOST_TOP_SPEED, approach, lane, turn, front);
            car.place(front, 0);
            queue.add(new Queued(car.id, car.movement(), false)); // every exit is open at the start
            front -= car.length + ApproachTraffic.STANDING_GAP + random.nextDouble() * MORE_STANDING_GAP;
        }
        return queue;
    }

    private void addApproaching(Approach approach) {
        boolean left = random.nextBoolean();
        int lane = left ? outerLane : 0;
        double front = APPROACHING_AT - APPROACHING_SPREAD * random.nextDouble();
        double speed = Double.POSITIVE_INFINITY;
        for (AdvancedCar ahead : cars)
            if (ahead.approach == approach && ahead.lane() == lane)
                speed = Math.min(speed, ApproachTraffic.followingSpeed(front, ahead.rear(), ahead.speed));
        AdvancedCar car = add(0, LEAST_TOP_SPEED, MOST_TOP_SPEED, approach, lane,
                left ? Turn.LEFT : Turn.RIGHT, APPROACHING_MOVES_OVER_AT);
        car.place(front, Math.min(car.topSpeed, speed));
    }

    /** In the outer lane, where nobody ever waits to turn left. */
    private AdvancedCar addSlowCar(double greenEnd) {
        double stopLine = -geometry.stopLineDistance();
        double front = stopLine - SLOW_SPEED * (greenEnd - SLOW_BEFORE_GREEN_ENDS);
        double arrival = Math.max(0, (ApproachTraffic.ENTRY - front) / SLOW_SPEED);
        AdvancedCar car = add(arrival, SLOW_SPEED, SLOW_SPEED, SLOW_APPROACH, outerLane, Turn.STRAIGHT, front);
        car.place(Math.max(front, ApproachTraffic.ENTRY), SLOW_SPEED);
        return car;
    }

    private void addArrivals(double seconds, AdvancedCar slow) {
        double meanGap = Approach.values().length * geometry.inboundLanes() / ARRIVALS_PER_SECOND;
        for (Approach approach : Approach.values())
            for (int lane = 0; lane <= outerLane; lane++) {
                double arrival = random.nextDouble() * meanGap;
                while (arrival < seconds) {
                    boolean inTheWay = approach == slow.approach && lane == slow.lane()
                            && arrival <= slow.arrival && arrival > slow.arrival - SLOW_HEADWAY;
                    Turn turn = turn(lane);
                    double moveOverAt = -55 - 40 * random.nextDouble();
                    // An arrival at exactly 0 would count as being on the road already.
                    if (!inTheWay) add(Math.max(arrival, ApproachTraffic.STEP), LEAST_TOP_SPEED,
                            MOST_TOP_SPEED, approach, lane, turn, moveOverAt);
                    arrival += MIN_SECONDS_BETWEEN_ARRIVALS
                            - (meanGap - MIN_SECONDS_BETWEEN_ARRIVALS) * Math.log(1 - random.nextDouble());
                }
            }
    }

    private Turn turn(int lane) {
        double drawn = random.nextDouble();
        Turn fromHere = lane == 0 ? Turn.LEFT : Turn.RIGHT;
        Turn fromTheOther = lane == 0 ? Turn.RIGHT : Turn.LEFT;
        if (drawn < TURNING_SHARE) return fromHere;
        return drawn < TURNING_SHARE + WRONG_LANE_SHARE ? fromTheOther : Turn.STRAIGHT;
    }
}
